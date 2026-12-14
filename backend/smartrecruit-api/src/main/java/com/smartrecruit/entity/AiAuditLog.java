package com.smartrecruit.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "ai_audit_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AiAuditLog {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String actor;

    @Column(nullable = false, length = 30)
    private String kind;

    @Column(length = 300)
    private String detail;

    @Column(nullable = false)
    private boolean blocked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
