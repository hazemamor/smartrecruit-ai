package com.smartrecruit.ai.rag;

import com.smartrecruit.ai.AiDtos.DocumentDto;
import com.smartrecruit.ai.AiDtos.RagAnswerDto;
import com.smartrecruit.ai.AiDtos.SourceDto;
import com.smartrecruit.ai.agent.LlmExecutor;
import com.smartrecruit.ai.config.AiProperties;
import com.smartrecruit.ai.config.LlmAvailability;
import com.smartrecruit.ai.guard.AiRateLimiter;
import com.smartrecruit.ai.guard.PromptGuard;
import com.smartrecruit.ai.prompts.Prompts;
import com.smartrecruit.ai.service.AiAuditService;
import com.smartrecruit.entity.HrDocument;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.Role;
import com.smartrecruit.repository.HrDocumentRepository;
import com.smartrecruit.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * RAG sur les documents RH autorisés (BF-12) : extraction, découpage, embeddings, stockage pgvector,
 * recherche sémantique, puis réponse avec sources. Les droits sont appliqués AVANT la récupération
 * (filtre de métadonnées dans la requête vectorielle) puis revérifiés en base.
 */
@Slf4j
@Service
public class RagService {

    public record Chunk(Long documentId, String title, String text, double score) { }

    private static final Set<String> CATEGORIES = Set.of("POLICY", "JOB_DESCRIPTION", "INTERVIEW_GUIDE", "PROCEDURE", "SKILLS_FRAMEWORK", "OTHER");
    private static final int MAX_CHUNKS = 400;

    private final VectorStore store;
    private final ChatClient chat;
    private final HrDocumentRepository docs;
    private final UserRepository users;
    private final AiProperties props;
    private final AiAuditService audit;
    private final PromptGuard guard;
    private final AiRateLimiter limiter;
    private final LlmExecutor llm;
    private final LlmAvailability availability;
    private final TextChunker chunker;
    private final DocumentTextExtractor extractor;

    public RagService(VectorStore store, ChatClient chat, HrDocumentRepository docs, UserRepository users, AiProperties props,
                      AiAuditService audit, PromptGuard guard, AiRateLimiter limiter, LlmExecutor llm,
                      LlmAvailability availability, TextChunker chunker, DocumentTextExtractor extractor) {
        this.store = store; this.chat = chat; this.docs = docs; this.users = users; this.props = props; this.audit = audit;
        this.guard = guard; this.limiter = limiter; this.llm = llm; this.availability = availability;
        this.chunker = chunker; this.extractor = extractor;
    }

    // ------------------------------------------------------------------ indexation

    public DocumentDto ingest(User me, MultipartFile file, String title, String category, String visibility) {
        availability.require();
        String t = title == null ? "" : title.replaceAll("\\p{Cntrl}", " ").trim();
        if (t.isEmpty() || t.length() > 200) throw bad(HttpStatus.BAD_REQUEST, "Le titre est obligatoire (200 caractères maximum).");
        String cat = category == null ? "OTHER" : category.trim().toUpperCase();
        if (!CATEGORIES.contains(cat)) throw bad(HttpStatus.BAD_REQUEST, "Catégorie invalide.");
        String vis = visibility == null ? HrDocument.STAFF : visibility.trim().toUpperCase();
        if (!vis.equals(HrDocument.STAFF) && !vis.equals(HrDocument.ADMIN)) throw bad(HttpStatus.BAD_REQUEST, "Visibilité invalide.");
        if (vis.equals(HrDocument.ADMIN) && me.getRole() != Role.ADMIN) throw bad(HttpStatus.FORBIDDEN, "Seul un administrateur peut publier un document réservé aux administrateurs.");

        var extracted = extractor.extract(file, props.getMaxDocChars());
        if (guard.containsHardInjection(extracted.text()) || guard.containsHardInjection(t)) {
            audit.log(me.getEmail(), "DOC_REJECTED", "instruction suspecte détectée à l'indexation", true);
            throw bad(HttpStatus.UNPROCESSABLE_ENTITY, "Le document contient des instructions destinées à une IA (tentative d'injection). Il n'a pas été indexé.");
        }
        List<String> parts = chunker.split(extracted.text(), props.getChunkChars(), props.getChunkOverlap());
        if (parts.isEmpty() || parts.size() > MAX_CHUNKS) throw bad(HttpStatus.UNPROCESSABLE_ENTITY, "Document inexploitable ou trop volumineux.");

        HrDocument doc = docs.save(HrDocument.builder().title(t).category(cat).visibility(vis).originalName(extracted.safeName())
                .sizeBytes(extracted.size()).chunkCount(parts.size()).uploadedBy(users.getReferenceById(me.getId())).build());
        try {
            List<Document> toIndex = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                toIndex.add(new Document(parts.get(i), Map.of(
                        "documentId", String.valueOf(doc.getId()), "title", t, "visibility", vis, "chunkIndex", i)));
            }
            llm.call(() -> { store.add(toIndex); return Boolean.TRUE; });
        } catch (RuntimeException e) {
            safeDeleteVectors(doc.getId());
            docs.deleteById(doc.getId());
            throw e;
        }
        audit.log(me.getEmail(), "DOC_INDEXED", "document#" + doc.getId() + " (" + parts.size() + " passages)", false);
        return new DocumentDto(doc.getId(), t, cat, vis, doc.getOriginalName(), doc.getSizeBytes(), parts.size(), me.getFullName(), doc.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> list(User me) {
        List<HrDocument> all = me.getRole() == Role.ADMIN ? docs.findAllByOrderByCreatedAtDesc()
                : docs.findByVisibilityOrderByCreatedAtDesc(HrDocument.STAFF);
        return all.stream().map(d -> new DocumentDto(d.getId(), d.getTitle(), d.getCategory(), d.getVisibility(), d.getOriginalName(),
                d.getSizeBytes(), d.getChunkCount(), d.getUploadedBy().getFullName(), d.getCreatedAt())).toList();
    }

    @Transactional
    public void delete(User me, Long id) {
        HrDocument d = docs.findById(id).orElseThrow(() -> bad(HttpStatus.NOT_FOUND, "Document introuvable."));
        boolean visible = me.getRole() == Role.ADMIN || HrDocument.STAFF.equals(d.getVisibility());
        if (!visible) throw bad(HttpStatus.NOT_FOUND, "Document introuvable.");
        if (me.getRole() != Role.ADMIN && !d.getUploadedBy().getId().equals(me.getId())) {
            throw bad(HttpStatus.FORBIDDEN, "Seul son auteur ou un administrateur peut supprimer ce document.");
        }
        safeDeleteVectors(id);
        docs.delete(d);
        audit.log(me.getEmail(), "DOC_DELETED", "document#" + id, false);
    }

    // ------------------------------------------------------------------ recherche

    /** Passages pertinents que {@code me} a le droit de lire (similarité >= seuil configuré). */
    public List<Chunk> retrieve(User me, String query) {
        availability.require();
        if (query == null || query.isBlank()) return List.of();
        SearchRequest.Builder req = SearchRequest.builder().query(query.trim()).topK(props.getRagTopK())
                .similarityThreshold(props.getRagMinScore());
        if (me.getRole() != Role.ADMIN) {
            req.filterExpression(new FilterExpressionBuilder().eq("visibility", HrDocument.STAFF).build());
        }
        List<Document> found = llm.call(() -> store.similaritySearch(req.build()));

        // Défense en profondeur : on revérifie en base la visibilité de chaque document retrouvé.
        Set<Long> ids = found.stream().map(d -> docId(d)).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, HrDocument> byId = docs.findAllById(ids).stream().collect(Collectors.toMap(HrDocument::getId, Function.identity()));
        List<Chunk> out = new ArrayList<>();
        for (Document d : found) {
            Long id = docId(d);
            HrDocument meta = id == null ? null : byId.get(id);
            if (meta == null) continue;
            if (me.getRole() != Role.ADMIN && !HrDocument.STAFF.equals(meta.getVisibility())) continue;
            out.add(new Chunk(id, meta.getTitle(), d.getText(), d.getScore() == null ? 0 : d.getScore()));
        }
        audit.log(me.getEmail(), "RAG_RETRIEVE", out.size() + " passage(s)", false);
        return out;
    }

    /** Réponse directe fondée sur les documents (endpoint /api/ai/rag/query). */
    public RagAnswerDto answer(User me, String question) {
        availability.require();
        limiter.check(me.getId());
        var verdict = guard.checkUserInput(question);
        if (verdict.blocked()) {
            audit.log(me.getEmail(), "GUARD_BLOCK", "RAG " + verdict.reason(), true);
            return new RagAnswerDto("Votre question a été bloquée par les garde-fous de sécurité (" + readable(verdict.reason()) + ").", List.of(), false);
        }
        List<Chunk> chunks = retrieve(me, question.trim());
        if (chunks.isEmpty()) return new RagAnswerDto(Prompts.RAG_NO_INFO, List.of(), false);   // aucun appel au LLM

        StringBuilder ctx = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            Chunk c = chunks.get(i);
            ctx.append('[').append(i + 1).append("] ")
                    .append(guard.wrapUntrusted("source " + (i + 1) + " : " + c.title(), c.text(), props.getChunkChars() + 300)).append("\n\n");
        }
        String user = "QUESTION : " + question.trim() + "\n\nCONTEXTE :\n" + ctx;
        String raw = llm.call(() -> chat.prompt().system(Prompts.ragSystem(guard.canary())).user(user).call().content());
        String answer = raw == null ? "" : raw;
        if (guard.leaksSecret(answer)) {
            audit.log(me.getEmail(), "GUARD_BLOCK", "RAG fuite du prompt système", true);
            return new RagAnswerDto("Réponse bloquée par les garde-fous de sécurité.", List.of(), false);
        }
        answer = guard.sanitizeOutput(answer);
        audit.log(me.getEmail(), "RAG_QUERY", chunks.size() + " source(s)", false);
        return new RagAnswerDto(answer.isBlank() ? Prompts.RAG_NO_INFO : answer, toSources(chunks), !answer.isBlank());
    }

    public static List<SourceDto> toSources(List<Chunk> chunks) {
        Map<Long, SourceDto> best = new LinkedHashMap<>();
        for (Chunk c : chunks) {
            String ex = c.text().replaceAll("\\s+", " ").trim();
            if (ex.length() > 180) ex = ex.substring(0, 180) + "…";
            best.merge(c.documentId(), new SourceDto(c.documentId(), c.title(), ex, c.score()),
                    (a, b) -> a.score() >= b.score() ? a : b);
        }
        return new ArrayList<>(best.values());
    }

    // ------------------------------------------------------------------ utilitaires

    private void safeDeleteVectors(Long documentId) {
        try {
            store.delete(new FilterExpressionBuilder().eq("documentId", String.valueOf(documentId)).build());
        } catch (RuntimeException e) {
            log.warn("Suppression des passages du document {} impossible", documentId, e);
        }
    }

    private static Long docId(Document d) {
        Object v = d.getMetadata().get("documentId");
        if (v == null) return null;
        try { return Long.valueOf(String.valueOf(v)); } catch (NumberFormatException e) { return null; }
    }

    static String readable(String reason) {
        return switch (reason == null ? "" : reason) {
            case "EMPTY" -> "message vide";
            case "TOO_LONG" -> "message trop long";
            case "PROMPT_INJECTION" -> "tentative d'injection détectée";
            default -> "motif de sécurité";
        };
    }

    private static ResponseStatusException bad(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
}
