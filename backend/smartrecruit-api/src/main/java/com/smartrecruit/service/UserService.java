package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.User;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public Page<UserDto> list(Pageable pageable) {
        return users.findAll(pageable).map(Mappers::user);
    }

    @Transactional
    public UserDto create(User admin, CreateUserRequest r) {
        String email = r.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette adresse e-mail est déjà utilisée.");
        }
        User u = users.save(User.builder().fullName(r.fullName().trim()).email(email)
                .passwordHash(encoder.encode(r.password())).role(r.role()).enabled(true).build());
        audit.log(admin.getEmail(), "USER_CREATED", "user#" + u.getId() + " (" + u.getRole() + ")");
        return Mappers.user(u);
    }

    @Transactional
    public UserDto update(User admin, Long id, UpdateUserRequest r) {
        User u = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
        boolean self = u.getId().equals(admin.getId());
        if (self && ((r.enabled() != null && !r.enabled()) || (r.role() != null && r.role() != u.getRole()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vous ne pouvez pas modifier votre propre rôle ni désactiver votre compte.");
        }
        if (r.fullName() != null && !r.fullName().isBlank()) u.setFullName(r.fullName().trim());
        if (r.role() != null) u.setRole(r.role());
        if (r.enabled() != null) u.setEnabled(r.enabled());
        audit.log(admin.getEmail(), "USER_UPDATED", "user#" + u.getId());
        return Mappers.user(u);
    }
}
