package com.smartrecruit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Trace d'une notification e-mail (envoyée, échouée ou ignorée). Aucun contenu ni adresse e-mail n'est stocké. */
@Entity
@Table(name = "notification_logs")
public class NotificationLog {

    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 40)
    private String type;

    @Column(length = 40)
    private String related;

    @Column(nullable = false, length = 10)
    private String status;

    @Column(length = 200)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public NotificationLog() { }

    public NotificationLog(Long userId, String type, String related, String status, String detail) {
        this.userId = userId;
        this.type = type;
        this.related = related;
        this.status = status;
        this.detail = detail == null || detail.length() <= 200 ? detail : detail.substring(0, 200);
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getType() { return type; }
    public String getRelated() { return related; }
    public String getStatus() { return status; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
