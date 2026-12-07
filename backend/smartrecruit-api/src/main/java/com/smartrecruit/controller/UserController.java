package com.smartrecruit.controller;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.User;
import com.smartrecruit.service.AuditService;
import com.smartrecruit.service.UserService;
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
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserService users;
    private final AuditService audit;

    @GetMapping("/api/users")
    public Page<UserDto> list(@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable p) {
        return users.list(p);
    }

    @PostMapping("/api/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto create(@AuthenticationPrincipal User me, @Valid @RequestBody CreateUserRequest r) {
        return users.create(me, r);
    }

    @PatchMapping("/api/users/{id}")
    public UserDto update(@AuthenticationPrincipal User me, @PathVariable Long id, @Valid @RequestBody UpdateUserRequest r) {
        return users.update(me, id, r);
    }

    @GetMapping("/api/audit")
    public Page<AuditDto> audit(@PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable p) {
        return audit.list(p);
    }
}
