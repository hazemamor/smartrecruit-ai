package com.smartrecruit.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "chat_messages")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ChatMessage {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    /** USER ou ASSISTANT. */
    @Column(nullable = false, length = 12)
    private String role;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    /** Sources citées (JSON), uniquement pour les réponses de l'assistant. */
    @Column(columnDefinition = "text")
    private String sources;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
