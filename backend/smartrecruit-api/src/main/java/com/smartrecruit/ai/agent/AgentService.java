package com.smartrecruit.ai.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrecruit.ai.AiDtos.ChatRequest;
import com.smartrecruit.ai.AiDtos.ChatResponse;
import com.smartrecruit.ai.AiDtos.MessageDto;
import com.smartrecruit.ai.AiDtos.SessionDto;
import com.smartrecruit.ai.AiDtos.SourceDto;
import com.smartrecruit.ai.config.AiProperties;
import com.smartrecruit.ai.config.LlmAvailability;
import com.smartrecruit.ai.guard.AiRateLimiter;
import com.smartrecruit.ai.guard.PromptGuard;
import com.smartrecruit.ai.prompts.Prompts;
import com.smartrecruit.ai.rag.RagService;
import com.smartrecruit.ai.service.AiAuditService;
import com.smartrecruit.ai.service.CandidateInsightService;
import com.smartrecruit.ai.service.PendingActionService;
import com.smartrecruit.ai.tools.RecruitmentTools;
import com.smartrecruit.entity.ChatMessage;
import com.smartrecruit.entity.ChatSession;
import com.smartrecruit.entity.User;
import com.smartrecruit.repository.ChatMessageRepository;
import com.smartrecruit.repository.ChatSessionRepository;
import com.smartrecruit.service.ApplicationService;
import com.smartrecruit.service.JobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Agent conversationnel (BF-11) : orchestre le LLM, les outils métier contrôlés et l'historique.
 * Chaîne de défense d'une requête : disponibilité → limitation de débit → filtre d'entrée → session du
 * demandeur → outils liés à son identité → délai maximal → filtre de sortie → journal d'audit.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService {

    private final ChatClient chat;
    private final AiProperties props;
    private final PromptGuard guard;
    private final AiRateLimiter limiter;
    private final LlmExecutor llm;
    private final LlmAvailability availability;
    private final ChatSessionRepository sessions;
    private final ChatMessageRepository messages;
    private final ApplicationService applications;
    private final JobService jobs;
    private final CandidateInsightService insights;
    private final RagService rag;
    private final PendingActionService actions;
    private final AiAuditService audit;
    private final ObjectMapper mapper;

    public ChatResponse chat(User me, ChatRequest req) {
        availability.require();
        limiter.check(me.getId());

        String msg = req.message() == null ? "" : req.message().trim();
        var verdict = guard.checkUserInput(msg);
        if (verdict.blocked()) {
            audit.log(me.getEmail(), "GUARD_BLOCK", verdict.reason() + " (longueur " + msg.length() + ")", true);
            return new ChatResponse(req.sessionId(), "Votre message a été bloqué par les garde-fous de sécurité ("
                    + readable(verdict.reason()) + "). Reformulez votre demande sans instruction destinée à l'assistant lui-même.",
                    List.of(), List.of(), true);
        }

        ChatSession session = resolveSession(me, req.sessionId(), msg);
        List<Message> history = loadHistory(session.getId());
        var deps = new RecruitmentTools.Deps(applications, jobs, insights, rag, actions, audit, guard);
        var tools = new RecruitmentTools(me, deps, session.getId(), props.getMaxToolCalls());

        String raw = llm.call(() -> chat.prompt()
                .system(Prompts.agentSystem(me, guard.canary()))
                .messages(history)
                .user(msg)
                .tools(tools)
                .call()
                .content());

        String answer = raw == null ? "" : raw;
        boolean blocked = false;
        if (guard.leaksSecret(answer)) {
            audit.log(me.getEmail(), "GUARD_BLOCK", "fuite du prompt système détectée dans la réponse", true);
            answer = "Je ne peux pas partager ce contenu.";
            blocked = true;
        }
        answer = guard.sanitizeOutput(answer);
        if (answer.isBlank()) answer = "Je n'ai pas pu produire de réponse. Reformulez votre demande.";

        List<SourceDto> sources = tools.sources();
        messages.save(ChatMessage.builder().sessionId(session.getId()).role("USER").content(msg).build());
        messages.save(ChatMessage.builder().sessionId(session.getId()).role("ASSISTANT").content(answer)
                .sources(sources.isEmpty() ? null : json(sources)).build());
        session.setUpdatedAt(java.time.Instant.now());
        sessions.save(session);   // remonte la conversation en tête de liste
        audit.log(me.getEmail(), "CHAT", "session#" + session.getId() + ", " + tools.callCount() + " appel(s) d'outil", blocked);
        return new ChatResponse(session.getId(), answer, sources, tools.proposals(), blocked);
    }

    @Transactional(readOnly = true)
    public List<SessionDto> sessions(User me) {
        return sessions.findByUserIdOrderByUpdatedAtDesc(me.getId()).stream()
                .map(s -> new SessionDto(s.getId(), s.getTitle(), s.getUpdatedAt())).toList();
    }

    @Transactional(readOnly = true)
    public List<MessageDto> history(User me, Long sessionId) {
        ChatSession s = owned(me, sessionId);
        return messages.findBySessionIdOrderByIdAsc(s.getId()).stream()
                .map(m -> new MessageDto(m.getId(), m.getRole(), m.getContent(), parseSources(m.getSources()), m.getCreatedAt())).toList();
    }

    @Transactional
    public void deleteSession(User me, Long sessionId) {
        sessions.delete(owned(me, sessionId));
        audit.log(me.getEmail(), "SESSION_DELETED", "session#" + sessionId, false);
    }

    // ------------------------------------------------------------------ internes

    private ChatSession resolveSession(User me, Long id, String firstMessage) {
        if (id != null) return owned(me, id);
        String title = firstMessage.replaceAll("\\s+", " ");
        if (title.length() > 60) title = title.substring(0, 60) + "…";
        return sessions.save(ChatSession.builder().userId(me.getId()).title(title).build());
    }

    private ChatSession owned(User me, Long id) {
        return sessions.findByIdAndUserId(id, me.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation introuvable."));
    }

    private List<Message> loadHistory(Long sessionId) {
        List<ChatMessage> last = new ArrayList<>(messages.findBySessionIdOrderByIdDesc(sessionId, PageRequest.of(0, props.getHistoryMessages())));
        Collections.reverse(last);
        List<Message> out = new ArrayList<>();
        for (ChatMessage m : last) out.add("USER".equals(m.getRole()) ? new UserMessage(m.getContent()) : new AssistantMessage(m.getContent()));
        return out;
    }

    private String json(Object o) {
        try { return mapper.writeValueAsString(o); } catch (JsonProcessingException e) { return null; }
    }

    private List<SourceDto> parseSources(String s) {
        if (s == null || s.isBlank()) return List.of();
        try { return mapper.readValue(s, new TypeReference<List<SourceDto>>() { }); } catch (JsonProcessingException e) { return List.of(); }
    }

    private static String readable(String reason) {
        return switch (reason == null ? "" : reason) {
            case "EMPTY" -> "message vide";
            case "TOO_LONG" -> "message trop long";
            case "PROMPT_INJECTION" -> "tentative d'injection détectée";
            default -> "motif de sécurité";
        };
    }
}
