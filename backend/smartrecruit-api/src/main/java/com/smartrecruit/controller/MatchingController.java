package com.smartrecruit.controller;

import com.smartrecruit.ai.ml.MatchingDtos.JobMatchingDto;
import com.smartrecruit.ai.ml.MatchingDtos.MatchRequestDto;
import com.smartrecruit.ai.ml.MatchingDtos.MatchingResultDto;
import com.smartrecruit.ai.ml.MatchingDtos.MlStatusDto;
import com.smartrecruit.ai.ml.MlMatchingService;
import com.smartrecruit.entity.User;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Matching CV / offre (Phase 8, BF-09 et BF-10). Réservé aux administrateurs et recruteurs : un candidat n'a
 * jamais accès à l'analyse IA. Les résultats sont des indicateurs d'aide à l'analyse, jamais des décisions.
 */
@RestController
@RequestMapping("/api/ai")
@PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
public class MatchingController {

    private final MlMatchingService matching;

    public MatchingController(MlMatchingService matching) { this.matching = matching; }

    @PostMapping("/match")
    public MatchingResultDto match(@AuthenticationPrincipal User me, @Valid @RequestBody MatchRequestDto r) {
        return matching.compute(me, r.applicationId());
    }

    @GetMapping("/matching/{applicationId}")
    public MatchingResultDto latest(@AuthenticationPrincipal User me, @PathVariable Long applicationId) {
        return matching.latest(me, applicationId);
    }

    @GetMapping("/matching/{applicationId}/history")
    public List<MatchingResultDto> history(@AuthenticationPrincipal User me, @PathVariable Long applicationId) {
        return matching.history(me, applicationId);
    }

    @PostMapping("/match/job/{jobId}")
    public JobMatchingDto matchJob(@AuthenticationPrincipal User me, @PathVariable Long jobId) {
        return matching.computeForJob(me, jobId);
    }

    @GetMapping("/matching/job/{jobId}")
    public JobMatchingDto ranking(@AuthenticationPrincipal User me, @PathVariable Long jobId) {
        return matching.ranking(me, jobId);
    }

    @GetMapping("/ml/status")
    public MlStatusDto status() { return matching.status(); }
}
