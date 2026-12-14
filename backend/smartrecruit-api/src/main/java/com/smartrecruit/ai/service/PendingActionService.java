package com.smartrecruit.ai.service;

import com.smartrecruit.ai.AiDtos.PendingActionDto;
import com.smartrecruit.ai.config.AiProperties;
import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.PendingAction;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.PendingStatus;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.PendingActionRepository;
import com.smartrecruit.security.Access;
import com.smartrecruit.service.ApplicationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Confirmation humaine (cahier 3.7) : l'agent ne fait que PROPOSER un changement de statut. Seul l'utilisateur
 * qui a reçu la proposition peut la confirmer, via l'API, et la règle métier normale de ApplicationService
 * s'applique alors. L'agent ne peut jamais proposer ACCEPTED ni REJECTED.
 */
@Service
@RequiredArgsConstructor
public class PendingActionService {

    private static final Set<ApplicationStatus> PROPOSABLE = EnumSet.of(ApplicationStatus.UNDER_REVIEW, ApplicationStatus.SHORTLISTED);
    private static final Set<ApplicationStatus> TERMINAL = EnumSet.of(ApplicationStatus.ACCEPTED, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN);

    private final PendingActionRepository repo;
    private final ApplicationRepository applications;
    private final ApplicationService applicationService;
    private final AiAuditService audit;
    private final AiProperties props;

    /** Appelé par l'outil proposeStatusChange. Les erreurs sont renvoyées au modèle sous forme de message. */
    @Transactional
    public PendingActionDto propose(User me, Long sessionId, Long applicationId, String status, String reason) {
        ApplicationStatus target;
        try { target = ApplicationStatus.valueOf(status == null ? "" : status.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Statut invalide. Valeurs permises : UNDER_REVIEW, SHORTLISTED."); }
        if (!PROPOSABLE.contains(target)) {
            throw new IllegalArgumentException("L'assistant ne peut proposer que UNDER_REVIEW ou SHORTLISTED. "
                    + "Accepter ou refuser une candidature est une décision réservée au recruteur.");
        }
        Application a = applications.findById(applicationId).orElseThrow(() -> new IllegalArgumentException("Candidature introuvable."));
        Access.requireOwnerOrAdmin(a.getJob().getCreatedBy().getId(), me);
        if (TERMINAL.contains(a.getStatus())) throw new IllegalArgumentException("Cette candidature est clôturée, aucun changement n'est proposable.");
        if (a.getStatus() == target) throw new IllegalArgumentException("La candidature a déjà ce statut.");

        String cleanReason = reason == null ? null : reason.replaceAll("\\p{Cntrl}", " ").trim();
        if (cleanReason != null && cleanReason.length() > 500) cleanReason = cleanReason.substring(0, 500);
        PendingAction p = repo.save(PendingAction.builder().userId(me.getId()).sessionId(sessionId).applicationId(applicationId)
                .targetStatus(target).reason(cleanReason).status(PendingStatus.PENDING)
                .expiresAt(Instant.now().plus(props.getPendingActionMinutes(), ChronoUnit.MINUTES)).build());
        audit.log(me.getEmail(), "ACTION_PROPOSED", "application#" + applicationId + " -> " + target, false);
        return dto(p, a.getCandidate().getFullName());
    }

    @Transactional(readOnly = true)
    public List<PendingActionDto> listPending(User me) {
        return repo.findByUserIdAndStatusAndExpiresAtAfterOrderByIdDesc(me.getId(), PendingStatus.PENDING, Instant.now())
                .stream().map(p -> dto(p, name(p.getApplicationId()))).toList();
    }

    @Transactional
    public PendingActionDto confirm(User me, Long id) {
        PendingAction p = open(me, id);
        if (Instant.now().isAfter(p.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette proposition a expiré. Demandez-la à nouveau à l'assistant.");
        }
        applicationService.updateStatus(me, p.getApplicationId(), p.getTargetStatus());   // règles métier + audit habituels
        p.setStatus(PendingStatus.CONFIRMED);
        p.setResolvedAt(Instant.now());
        audit.log(me.getEmail(), "ACTION_CONFIRMED", "application#" + p.getApplicationId() + " -> " + p.getTargetStatus(), false);
        return dto(p, name(p.getApplicationId()));
    }

    @Transactional
    public PendingActionDto cancel(User me, Long id) {
        PendingAction p = open(me, id);
        p.setStatus(PendingStatus.CANCELLED);
        p.setResolvedAt(Instant.now());
        audit.log(me.getEmail(), "ACTION_CANCELLED", "application#" + p.getApplicationId(), false);
        return dto(p, name(p.getApplicationId()));
    }

    private PendingAction open(User me, Long id) {
        PendingAction p = repo.findByIdAndUserId(id, me.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proposition introuvable."));
        if (p.getStatus() != PendingStatus.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette proposition est déjà traitée.");
        return p;
    }

    private String name(Long applicationId) {
        return applications.findById(applicationId).map(a -> a.getCandidate().getFullName()).orElse("—");
    }

    private static PendingActionDto dto(PendingAction p, String candidateName) {
        return new PendingActionDto(p.getId(), p.getApplicationId(), candidateName, p.getTargetStatus().name(),
                p.getReason(), p.getStatus().name(), p.getExpiresAt());
    }
}
