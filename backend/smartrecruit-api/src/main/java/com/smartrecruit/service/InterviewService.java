package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.Interview;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.InterviewStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.InterviewRepository;
import com.smartrecruit.security.Access;
import com.smartrecruit.notification.NotificationEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class InterviewService {

    private final InterviewRepository interviews;
    private final ApplicationRepository applications;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    @Transactional
    public InterviewDto schedule(User me, InterviewRequest r) {
        Application a = applications.findById(r.applicationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidature introuvable."));
        Access.requireOwnerOrAdmin(a.getJob().getCreatedBy().getId(), me);
        if (a.getStatus() == ApplicationStatus.WITHDRAWN || a.getStatus() == ApplicationStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Impossible de planifier un entretien pour cette candidature.");
        }
        a.setStatus(ApplicationStatus.INTERVIEW);
        Interview i = interviews.save(Interview.builder().application(a).scheduledAt(r.scheduledAt())
                .format(r.format().trim()).location(r.location()).status(InterviewStatus.SCHEDULED).build());
        audit.log(me.getEmail(), "INTERVIEW_SCHEDULED", "interview#" + i.getId());
        events.publishEvent(new NotificationEvents.InterviewScheduled(i.getId()));
        return Mappers.interview(i);
    }

    @Transactional(readOnly = true)
    public Page<InterviewDto> list(User me, Pageable pageable) {
        Page<Interview> page = switch (me.getRole()) {
            case CANDIDATE -> interviews.findByApplicationCandidateId(me.getId(), pageable);
            case RECRUITER -> interviews.findByApplicationJobCreatedById(me.getId(), pageable);
            case ADMIN -> interviews.findAll(pageable);
        };
        return page.map(Mappers::interview);
    }

    @Transactional
    public InterviewDto evaluate(User me, Long id, EvaluationRequest r) {
        Interview i = owned(me, id);
        if (i.getStatus() == InterviewStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet entretien a été annulé.");
        }
        i.setScore(r.score());
        i.setNotes(r.notes());
        i.setEvaluation(r.evaluation());
        i.setStatus(InterviewStatus.COMPLETED);
        audit.log(me.getEmail(), "INTERVIEW_EVALUATED", "interview#" + id);
        return Mappers.interview(i);
    }

    @Transactional
    public InterviewDto updateStatus(User me, Long id, InterviewStatus status) {
        Interview i = owned(me, id);
        if (i.getStatus() != InterviewStatus.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un entretien planifié peut être modifié.");
        }
        i.setStatus(status);
        audit.log(me.getEmail(), "INTERVIEW_" + status, "interview#" + id);
        if (status == InterviewStatus.CANCELLED) events.publishEvent(new NotificationEvents.InterviewCancelled(id));
        return Mappers.interview(i);
    }

    private Interview owned(User me, Long id) {
        Interview i = interviews.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entretien introuvable."));
        Access.requireOwnerOrAdmin(i.getApplication().getJob().getCreatedBy().getId(), me);
        return i;
    }
}
