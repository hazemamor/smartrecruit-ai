package com.smartrecruit.controller;

import com.smartrecruit.dto.Dtos.DashboardDto;
import com.smartrecruit.entity.User;
import com.smartrecruit.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboard;

    @GetMapping("/overview")
    public DashboardDto overview(@AuthenticationPrincipal User me) { return dashboard.overview(me); }
}
