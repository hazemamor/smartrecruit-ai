package com.smartrecruit.notification;

import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.Interview;
import com.smartrecruit.entity.NotificationLog;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.notification.NotificationEvents.ApplicationStatusChanged;
import com.smartrecruit.notification.NotificationEvents.ApplicationSubmitted;
import com.smartrecruit.notification.NotificationEvents.InterviewCancelled;
import com.smartrecruit.notification.NotificationEvents.InterviewScheduled;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.InterviewRepository;
import com.smartrecruit.repository.NotificationLogRepository;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Notifications e-mail aux candidats : candidature reçue, changement de statut, entretien planifié ou annulé.
 * Les envois se font APRÈS validation de la transaction métier et en tâche de fond : une panne SMTP n'empêche jamais
 * un recruteur de changer un statut. Chaque tentative est tracée (notification_logs), sans contenu ni adresse.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    /** Données nécessaires à un e-mail, lues dans une transaction courte puis utilisées hors transaction. */
    private record Target(Long userId, String email, String fullName, String jobTitle, ZonedDateTime when, String format, String location) { }

    private final ObjectProvider<JavaMailSender> mailSender;
    private final NotificationProperties props;
    private final NotificationLogRepository logs;
    private final ApplicationRepository applications;
    private final InterviewRepository interviews;
    private final TransactionTemplate readTx;

    public NotificationService(ObjectProvider<JavaMailSender> mailSender, NotificationProperties props,
                               NotificationLogRepository logs, ApplicationRepository applications,
                               InterviewRepository interviews, PlatformTransactionManager transactionManager) {
        this.mailSender = mailSender;
        this.props = props;
        this.logs = logs;
        this.applications = applications;
        this.interviews = interviews;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    // ------------------------------------------------------------------------------------------ écouteurs

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSubmitted(ApplicationSubmitted e) {
        safely("APPLICATION_RECEIVED", "application#" + e.applicationId(), () -> {
            Target t = readTx.execute(s -> applicationTarget(e.applicationId()));
            deliver(t, "APPLICATION_RECEIVED", "application#" + e.applicationId(),
                    EmailTemplates.applicationSubmitted(t.fullName(), t.jobTitle(), applicationsUrl()));
        });
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStatusChanged(ApplicationStatusChanged e) {
        String type = "APPLICATION_" + e.current();
        safely(type, "application#" + e.applicationId(), () -> {
            if (e.current() == ApplicationStatus.WITHDRAWN || e.current() == ApplicationStatus.SUBMITTED) return;   // initié par le candidat
            Target t = readTx.execute(s -> applicationTarget(e.applicationId()));
            if (e.current() == ApplicationStatus.REJECTED && !props.isNotifyRejection()) {
                record(t.userId(), type, "application#" + e.applicationId(), NotificationLog.SKIPPED, "refus non notifiés (configuration)");
                return;
            }
            EmailTemplates.Message m = EmailTemplates.statusChanged(t.fullName(), t.jobTitle(), e.current(), applicationsUrl());
            if (m != null) deliver(t, type, "application#" + e.applicationId(), m);
        });
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInterviewScheduled(InterviewScheduled e) {
        safely("INTERVIEW_SCHEDULED", "interview#" + e.interviewId(), () -> {
            Target t = readTx.execute(s -> interviewTarget(e.interviewId()));
            deliver(t, "INTERVIEW_SCHEDULED", "interview#" + e.interviewId(),
                    EmailTemplates.interviewScheduled(t.fullName(), t.jobTitle(), t.when(), t.format(), t.location(), frontend("/interviews")));
        });
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInterviewCancelled(InterviewCancelled e) {
        safely("INTERVIEW_CANCELLED", "interview#" + e.interviewId(), () -> {
            Target t = readTx.execute(s -> interviewTarget(e.interviewId()));
            deliver(t, "INTERVIEW_CANCELLED", "interview#" + e.interviewId(),
                    EmailTemplates.interviewCancelled(t.fullName(), t.jobTitle(), t.when(), applicationsUrl()));
        });
    }

    // ------------------------------------------------------------------------------------------ lecture des données

    private Target applicationTarget(Long applicationId) {
        Application a = applications.findById(applicationId).orElseThrow(() -> new IllegalStateException("Candidature introuvable"));
        return new Target(a.getCandidate().getId(), a.getCandidate().getEmail(), a.getCandidate().getFullName(),
                a.getJob().getTitle(), null, null, null);
    }

    private Target interviewTarget(Long interviewId) {
        Interview i = interviews.findById(interviewId).orElseThrow(() -> new IllegalStateException("Entretien introuvable"));
        Application a = i.getApplication();
        return new Target(a.getCandidate().getId(), a.getCandidate().getEmail(), a.getCandidate().getFullName(),
                a.getJob().getTitle(), i.getScheduledAt().atZone(zone()), i.getFormat(), i.getLocation());
    }

    // ------------------------------------------------------------------------------------------ envoi

    private void deliver(Target t, String type, String related, EmailTemplates.Message m) {
        if (!props.isEnabled()) {
            record(t.userId(), type, related, NotificationLog.SKIPPED, "notifications désactivées");
            return;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            record(t.userId(), type, related, NotificationLog.SKIPPED, "SMTP non configuré (spring.mail.host)");
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(new InternetAddress(props.getFrom()));
            helper.setTo(t.email());
            helper.setSubject(m.subject());
            helper.setText(m.text(), m.html());
            sender.send(message);
            record(t.userId(), type, related, NotificationLog.SENT, null);
        } catch (MessagingException | MailException ex) {
            log.warn("Envoi e-mail impossible ({}) : {}", type, ex.getClass().getSimpleName());
            record(t.userId(), type, related, NotificationLog.FAILED, ex.getClass().getSimpleName());
        }
    }

    private void safely(String type, String related, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.warn("Notification {} ignorée ({}) : {}", type, related, ex.getClass().getSimpleName());
            record(null, type, related, NotificationLog.FAILED, ex.getClass().getSimpleName());
        }
    }

    private void record(Long userId, String type, String related, String status, String detail) {
        try {
            logs.save(new NotificationLog(userId, type, related, status, detail));
        } catch (RuntimeException ex) {
            log.warn("Journal de notification indisponible : {}", ex.getClass().getSimpleName());
        }
    }

    private ZoneId zone() {
        try { return ZoneId.of(props.getTimezone()); }
        catch (DateTimeException ex) { return ZoneId.of("UTC"); }
    }

    private String applicationsUrl() { return frontend("/applications"); }

    private String frontend(String path) {
        String base = props.getFrontendUrl() == null ? "" : props.getFrontendUrl().trim().replaceAll("/+$", "");
        return base + path;
    }
}
