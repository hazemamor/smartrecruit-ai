package com.smartrecruit.controller;

import com.smartrecruit.ai.AiDtos.*;
import com.smartrecruit.ai.agent.AgentService;
import com.smartrecruit.ai.config.AiProperties;
import com.smartrecruit.ai.config.LlmAvailability;
import com.smartrecruit.ai.rag.RagService;
import com.smartrecruit.ai.service.AiAuditService;
import com.smartrecruit.ai.service.PendingActionService;
import com.smartrecruit.entity.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** API IA : réservée aux administrateurs et recruteurs (un candidat n'a jamais accès à l'analyse IA). */
@RestController
@RequestMapping("/api/ai")
@PreAuthorize("hasAnyRole('ADMIN','RECRUITER')")
@RequiredArgsConstructor
public class AiController {

    private final AgentService agent;
    private final RagService rag;
    private final PendingActionService actions;
    private final AiAuditService audit;
    private final LlmAvailability availability;
    private final AiProperties props;

    @GetMapping("/status")
    public AiStatusDto status() {
        return new AiStatusDto(availability.configured(), availability.chatModel(), availability.embeddingModel(), props.getMaxMessageChars());
    }

    // ---- Agent ----
    @PostMapping("/chat")
    public ChatResponse chat(@AuthenticationPrincipal User me, @Valid @RequestBody ChatRequest r) {
        return agent.chat(me, r);
    }

    @GetMapping("/sessions")
    public List<SessionDto> sessions(@AuthenticationPrincipal User me) { return agent.sessions(me); }

    @GetMapping("/sessions/{id}/messages")
    public List<MessageDto> messages(@AuthenticationPrincipal User me, @PathVariable Long id) { return agent.history(me, id); }

    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSession(@AuthenticationPrincipal User me, @PathVariable Long id) { agent.deleteSession(me, id); }

    // ---- Confirmation humaine des actions proposées ----
    @GetMapping("/actions")
    public List<PendingActionDto> pending(@AuthenticationPrincipal User me) { return actions.listPending(me); }

    @PostMapping("/actions/{id}/confirm")
    public PendingActionDto confirm(@AuthenticationPrincipal User me, @PathVariable Long id) { return actions.confirm(me, id); }

    @PostMapping("/actions/{id}/cancel")
    public PendingActionDto cancel(@AuthenticationPrincipal User me, @PathVariable Long id) { return actions.cancel(me, id); }

    // ---- RAG ----
    @PostMapping("/rag/query")
    public RagAnswerDto ragQuery(@AuthenticationPrincipal User me, @Valid @RequestBody RagQueryRequest r) {
        return rag.answer(me, r.question());
    }

    @GetMapping("/documents")
    public List<DocumentDto> documents(@AuthenticationPrincipal User me) { return rag.list(me); }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentDto upload(@AuthenticationPrincipal User me,
                              @RequestParam("file") MultipartFile file,
                              @RequestParam("title") String title,
                              @RequestParam(value = "category", defaultValue = "OTHER") String category,
                              @RequestParam(value = "visibility", defaultValue = "STAFF") String visibility) {
        return rag.ingest(me, file, title, category, visibility);
    }

    @DeleteMapping("/documents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDocument(@AuthenticationPrincipal User me, @PathVariable Long id) { rag.delete(me, id); }

    // ---- Audit IA (admin) ----
    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<AiAuditDto> audit(@PageableDefault(size = 30, sort = "createdAt", direction = Sort.Direction.DESC) Pageable p) {
        return audit.list(p);
    }
}
