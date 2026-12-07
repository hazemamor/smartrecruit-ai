package com.smartrecruit.controller;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.JobStatus;
import com.smartrecruit.service.JobService;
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
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobService jobs;

    @GetMapping
    public Page<JobDto> list(@AuthenticationPrincipal User me,
                             @RequestParam(required = false) String q,
                             @RequestParam(required = false) JobStatus status,
                             @PageableDefault(size = 9, sort = "createdAt", direction = Sort.Direction.DESC) Pageable p) {
        return jobs.search(me, q, status, p);
    }

    @GetMapping("/{id}")
    public JobDto get(@AuthenticationPrincipal User me, @PathVariable Long id) { return jobs.get(me, id); }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    @ResponseStatus(HttpStatus.CREATED)
    public JobDto create(@AuthenticationPrincipal User me, @Valid @RequestBody JobRequest r) { return jobs.create(me, r); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    public JobDto update(@AuthenticationPrincipal User me, @PathVariable Long id, @Valid @RequestBody JobRequest r) {
        return jobs.update(me, id, r);
    }

    @PatchMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    public JobDto publish(@AuthenticationPrincipal User me, @PathVariable Long id) { return jobs.publish(me, id); }

    @PatchMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    public JobDto close(@AuthenticationPrincipal User me, @PathVariable Long id) { return jobs.close(me, id); }
}
