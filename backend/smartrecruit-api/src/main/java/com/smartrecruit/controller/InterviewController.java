package com.smartrecruit.controller;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.User;
import com.smartrecruit.service.InterviewService;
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
@RequestMapping("/api/interviews")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService interviews;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewDto schedule(@AuthenticationPrincipal User me, @Valid @RequestBody InterviewRequest r) {
        return interviews.schedule(me, r);
    }

    @GetMapping
    public Page<InterviewDto> list(@AuthenticationPrincipal User me,
                                   @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.DESC) Pageable p) {
        return interviews.list(me, p);
    }

    @PostMapping("/{id}/evaluation")
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    public InterviewDto evaluate(@AuthenticationPrincipal User me, @PathVariable Long id, @Valid @RequestBody EvaluationRequest r) {
        return interviews.evaluate(me, id, r);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
    public InterviewDto status(@AuthenticationPrincipal User me, @PathVariable Long id, @Valid @RequestBody InterviewStatusRequest r) {
        return interviews.updateStatus(me, id, r.status());
    }
}
