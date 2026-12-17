package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.Job;
import com.smartrecruit.entity.Resume;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.JobStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.JobRepository;
import com.smartrecruit.repository.ResumeRepository;
import com.smartrecruit.repository.UserRepository;
import com.smartrecruit.security.Access;
import jakarta.persistence.criteria.Predicate;
import com.smartrecruit.notification.NotificationEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ApplicationService {

    private final ApplicationRepository applications;
    private final JobRepository jobs;
    private final ResumeRepository resumes;
    private final UserRepository users;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    @Transactional
    public ApplicationDto create(User me, ApplicationRequest r) {
        Job job = jobs.findById(r.jobId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offre introuvable."));
        if (job.getStatus() != JobStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette offre n'accepte plus de candidatures.");
        }
        if (job.getDeadline() != null && job.getDeadline().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La date limite de cette offre est dépassée.");
        }
        if (applications.existsByCandidateIdAndJobId(me.getId(), job.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Vous avez déjà postulé à cette offre.");
        }
        Resume resume = resumes.findById(r.resumeId())
                .filter(x -> x.getOwner().getId().equals(me.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "CV invalide : choisissez l'un de vos CV."));

        Application a = applications.save(Application.builder()
                .candidate(users.getReferenceById(me.getId())).job(job).resume(resume)
                .coverLetter(r.coverLetter() == null || r.coverLetter().isBlank() ? null : r.coverLetter().trim())
                .status(ApplicationStatus.SUBMITTED).build());
        events.publishEvent(new NotificationEvents.ApplicationSubmitted(a.getId()));   // e-mail « candidature reçue » après validation
        return Mappers.application(a);
    }

    @Transactional(readOnly = true)
    public Page<ApplicationDto> list(User me, ApplicationStatus status, Long jobId, Pageable pageable) {
        Specification<Application> spec = (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (me.getRole() == Role.CANDIDATE) p.add(cb.equal(root.get("candidate").get("id"), me.getId()));
            if (me.getRole() == Role.RECRUITER) p.add(cb.equal(root.get("job").get("createdBy").get("id"), me.getId()));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (jobId != null) p.add(cb.equal(root.get("job").get("id"), jobId));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return applications.findAll(spec, pageable).map(Mappers::application);
    }

    @Transactional
    public ApplicationDto updateStatus(User me, Long id, ApplicationStatus next) {
        Application a = applications.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidature introuvable."));
        if (a.getStatus() == ApplicationStatus.WITHDRAWN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette candidature a été retirée.");
        }
        if (me.getRole() == Role.CANDIDATE) {
            if (!a.getCandidate().getId().equals(me.getId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé.");
            if (next != ApplicationStatus.WITHDRAWN) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vous pouvez uniquement retirer votre candidature.");
        } else {
            Access.requireOwnerOrAdmin(a.getJob().getCreatedBy().getId(), me);
            if (next == ApplicationStatus.WITHDRAWN) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seul le candidat peut retirer sa candidature.");
        }
        ApplicationStatus previous = a.getStatus();
        a.setStatus(next);
        audit.log(me.getEmail(), "APPLICATION_STATUS_" + next, "application#" + id);
        if (previous != next) events.publishEvent(new NotificationEvents.ApplicationStatusChanged(id, previous, next));
        return Mappers.application(a);
    }
}
