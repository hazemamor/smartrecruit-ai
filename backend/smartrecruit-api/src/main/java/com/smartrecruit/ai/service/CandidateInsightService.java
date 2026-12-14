package com.smartrecruit.ai.service;

import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.security.Access;
import com.smartrecruit.service.ResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;

/**
 * Vue consolidée d'une candidature pour l'agent IA. Les droits sont vérifiés ici, côté serveur, avec les mêmes
 * règles que le reste de l'API : un recruteur ne voit que les candidatures de ses offres.
 * Minimisation : l'e-mail et les coordonnées du candidat ne sont jamais exposés au modèle.
 */
@Service
@RequiredArgsConstructor
public class CandidateInsightService {

    private static final int RESUME_CHARS = 20_000;

    public record Insight(Long applicationId, String candidateName, Long jobId, String jobTitle,
                          ApplicationStatus status, String coverLetter, String resumeText,
                          MatchingService.Result matching) { }

    private final ApplicationRepository applications;
    private final ResumeService resumes;
    private final MatchingService matching;

    @Transactional(readOnly = true)
    public Insight analyze(User me, Long applicationId) {
        if (me.getRole() == Role.CANDIDATE) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé.");
        Application a = applications.findById(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidature introuvable."));
        Access.requireOwnerOrAdmin(a.getJob().getCreatedBy().getId(), me);

        String text = a.getResume() == null ? "" : resumes.textOf(a.getResume(), RESUME_CHARS);
        var result = matching.compute(new ArrayList<>(a.getJob().getRequiredSkills()),
                new ArrayList<>(a.getJob().getNiceToHaveSkills()), text);
        return new Insight(a.getId(), a.getCandidate().getFullName(), a.getJob().getId(), a.getJob().getTitle(),
                a.getStatus(), a.getCoverLetter(), text, result);
    }
}
