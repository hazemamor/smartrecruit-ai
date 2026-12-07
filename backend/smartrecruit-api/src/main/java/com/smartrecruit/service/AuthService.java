package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.Role;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.UserRepository;
import com.smartrecruit.security.JwtService;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authManager;
    private final JwtService jwt;
    private final AuditService audit;

    /** L'inscription publique crée toujours un compte CANDIDATE. */
    @Transactional
    public AuthResponse register(RegisterRequest r) {
        String email = r.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette adresse e-mail est déjà utilisée.");
        }
        User u = users.save(User.builder().fullName(r.fullName().trim()).email(email)
                .passwordHash(encoder.encode(r.password())).role(Role.CANDIDATE).enabled(true).build());
        return tokens(u);
    }

    public AuthResponse login(LoginRequest r) {
        String email = r.email().trim().toLowerCase();
        authManager.authenticate(new UsernamePasswordAuthenticationToken(email, r.password()));
        User u = users.findByEmailIgnoreCase(email).orElseThrow();
        audit.log(u.getEmail(), "LOGIN", null);
        return tokens(u);
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(String refreshToken) {
        try {
            var claims = jwt.parse(refreshToken);
            if (!JwtService.REFRESH.equals(claims.get("type", String.class))) throw new JwtException("type");
            User u = users.findByEmailIgnoreCase(claims.getSubject()).filter(User::isEnabled).orElseThrow();
            return tokens(u);
        } catch (JwtException | IllegalArgumentException | java.util.NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expirée, reconnectez-vous.");
        }
    }

    private AuthResponse tokens(User u) {
        return new AuthResponse(jwt.generate(u, JwtService.ACCESS), jwt.generate(u, JwtService.REFRESH), Mappers.user(u));
    }
}
