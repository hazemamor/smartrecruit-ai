package com.smartrecruit.controller;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.service.ApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applications;

    @PostMapping
    @PreAuthorize("hasRole('CANDIDATE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationDto create(@AuthenticationPrincipal User me, @Valid @RequestBody ApplicationRequest r) {
        return applications.create(me, r);
    }

    @GetMapping
    public Page<ApplicationDto> list(@AuthenticationPrincipal User me,
                                     @RequestParam(required = false) ApplicationStatus status,
                                     @RequestParam(required = false) Long jobId,
                                     @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable p) {
        return applications.list(me, status, jobId, p);
    }

    @PatchMapping("/{id}/status")
    public ApplicationDto status(@AuthenticationPrincipal User me, @PathVariable Long id, @Valid @RequestBody StatusRequest r) {
        return applications.updateStatus(me, id, r.status());
    }
}
