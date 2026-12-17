package com.smartrecruit.controller;

import com.smartrecruit.analytics.AnalyticsDtos.AnalyticsDto;
import com.smartrecruit.analytics.AnalyticsService;
import com.smartrecruit.entity.User;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Statistiques avancées (évolution des candidatures, entretiens, résultats ML). Administrateurs et recruteurs uniquement. */
@RestController
@RequestMapping("/api/dashboard/analytics")
@PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) { this.analytics = analytics; }

    @GetMapping
    public AnalyticsDto get(@AuthenticationPrincipal User me, @RequestParam(defaultValue = "90") int days) {
        return analytics.analytics(me, days);
    }
}
