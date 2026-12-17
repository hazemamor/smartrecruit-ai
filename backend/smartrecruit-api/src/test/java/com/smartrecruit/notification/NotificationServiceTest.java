package com.smartrecruit.notification;

import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.Job;
import com.smartrecruit.entity.NotificationLog;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.notification.NotificationEvents.ApplicationStatusChanged;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.InterviewRepository;
import com.smartrecruit.repository.NotificationLogRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceTest {

    private ApplicationRepository applications;
    private NotificationLogRepository logs;
    private JavaMailSender sender;
    private ObjectProvider<JavaMailSender> provider;
    private NotificationProperties props;
    private NotificationService service;
    private final List<NotificationLog> saved = new ArrayList<>();

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        applications = mock(ApplicationRepository.class);
        logs = mock(NotificationLogRepository.class);
        sender = mock(JavaMailSender.class);
        provider = mock(ObjectProvider.class);
        props = new NotificationProperties();

        User candidate = User.builder().id(2L).fullName("Ahmed Ben Ali").email("ahmed@mail.tn").role(Role.CANDIDATE).build();
        Job job = Job.builder().id(5L).title("Stage PFE - DevOps").build();
        Application a = Application.builder().id(7L).candidate(candidate).job(job).status(ApplicationStatus.UNDER_REVIEW).build();
        when(applications.findById(7L)).thenReturn(Optional.of(a));
        when(provider.getIfAvailable()).thenReturn(sender);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        when(logs.save(any())).thenAnswer(inv -> {
            NotificationLog l = inv.getArgument(0);
            saved.add(l);
            return l;
        });
        service = new NotificationService(provider, props, logs, applications, mock(InterviewRepository.class), mock(PlatformTransactionManager.class));
    }

    private static ApplicationStatusChanged change(ApplicationStatus to) {
        return new ApplicationStatusChanged(7L, ApplicationStatus.SUBMITTED, to);
    }

    @Test
    void sendsOneEmailAndLogsIt() {
        service.onStatusChanged(change(ApplicationStatus.UNDER_REVIEW));
        verify(sender).send(any(MimeMessage.class));
        assertEquals(1, saved.size());
        assertEquals(NotificationLog.SENT, saved.get(0).getStatus());
        assertEquals("APPLICATION_UNDER_REVIEW", saved.get(0).getType());
        assertEquals("application#7", saved.get(0).getRelated());
    }

    @Test
    void withdrawalMadeByTheCandidateSendsNothing() {
        service.onStatusChanged(change(ApplicationStatus.WITHDRAWN));
        verify(sender, never()).send(any(MimeMessage.class));
        assertTrue(saved.isEmpty());
    }

    @Test
    void disabledNotificationsAreSkippedAndLogged() {
        props.setEnabled(false);
        service.onStatusChanged(change(ApplicationStatus.ACCEPTED));
        verify(sender, never()).send(any(MimeMessage.class));
        assertEquals(NotificationLog.SKIPPED, saved.get(0).getStatus());
    }

    @Test
    void rejectionCanBeLeftToTheRecruiter() {
        props.setNotifyRejection(false);
        service.onStatusChanged(change(ApplicationStatus.REJECTED));
        verify(sender, never()).send(any(MimeMessage.class));
        assertEquals(NotificationLog.SKIPPED, saved.get(0).getStatus());
    }

    @Test
    void missingSmtpConfigurationIsSkippedNotFatal() {
        when(provider.getIfAvailable()).thenReturn(null);
        service.onStatusChanged(change(ApplicationStatus.SHORTLISTED));
        assertEquals(NotificationLog.SKIPPED, saved.get(0).getStatus());
    }

    @Test
    void smtpFailureIsLoggedWithoutPersonalDataAndDoesNotThrow() {
        doThrow(new MailSendException("Connection refused to ahmed@mail.tn")).when(sender).send(any(MimeMessage.class));
        service.onStatusChanged(change(ApplicationStatus.INTERVIEW));
        assertEquals(NotificationLog.FAILED, saved.get(0).getStatus());
        assertEquals("MailSendException", saved.get(0).getDetail());
        assertFalse(saved.get(0).getDetail().contains("@"));
    }
}
