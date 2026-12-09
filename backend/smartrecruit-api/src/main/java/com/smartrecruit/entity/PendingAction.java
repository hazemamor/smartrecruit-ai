package com.smartrecruit.entity;

import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.PendingStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** Action proposée par l'agent IA, en attente de la confirmation du recruteur. */
@Entity
@Table(name = "ai_pending_actions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PendingAction {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "session_id")
    private Long sessionId;

    @Column(name = "application_id", nullable = false)
    private Long applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_status", nullable = false, length = 20)
    private ApplicationStatus targetStatus;

    @Column(length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private PendingStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
