package com.smartrecruit.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Objets de transfert de l'API IA. */
public final class AiDtos {
    private AiDtos() { }

    public record ChatRequest(Long sessionId, @NotBlank @Size(max = 4000) String message) { }

    public record SourceDto(Long documentId, String title, String excerpt, double score) { }

    public record PendingActionDto(Long id, Long applicationId, String candidateName, String targetStatus,
                                   String reason, String status, Instant expiresAt) { }

    public record ChatResponse(Long sessionId, String answer, List<SourceDto> sources,
                               List<PendingActionDto> pendingActions, boolean blocked) { }

    public record SessionDto(Long id, String title, Instant updatedAt) { }

    public record MessageDto(Long id, String role, String content, List<SourceDto> sources, Instant createdAt) { }

    public record RagQueryRequest(@NotBlank @Size(max = 2000) String question) { }

    public record RagAnswerDto(String answer, List<SourceDto> sources, boolean grounded) { }

    public record DocumentDto(Long id, String title, String category, String visibility, String originalName,
                              long sizeBytes, int chunkCount, String uploadedByName, Instant createdAt) { }

    public record AiStatusDto(boolean configured, String chatModel, String embeddingModel, int maxMessageChars) { }

    public record AiAuditDto(Long id, String actor, String kind, String detail, boolean blocked, Instant createdAt) { }
}
