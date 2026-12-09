package com.smartrecruit.ai.agent;

import com.smartrecruit.ai.config.AiProperties;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Exécute les appels au fournisseur LLM avec un délai maximal (cahier 7.7 : limitation du temps d'exécution)
 * et transforme toute défaillance en erreur HTTP contrôlée, sans exposer de détail technique.
 */
@Slf4j
@Component
public class LlmExecutor {

    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
    private final int timeoutSeconds;

    public LlmExecutor(AiProperties props) { this.timeoutSeconds = props.getTimeoutSeconds(); }

    public <T> T call(Supplier<T> task) {
        Future<T> f = pool.submit((Callable<T>) task::get);
        try {
            return f.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "L'assistant met trop de temps à répondre. Réessayez.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            f.cancel(true);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Requête interrompue.");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ResponseStatusException r) throw r;
            log.error("Échec de l'appel au fournisseur LLM : {}", chainMessage(e.getCause()), e.getCause());
            throw diagnose(e.getCause());
        }
    }

    /**
     * Traduit l'erreur technique du fournisseur en message actionnable pour l'utilisateur, sans jamais exposer
     * de clé, d'URL interne ni de contenu de prompt. Le détail complet reste dans les journaux du backend.
     */
    static ResponseStatusException diagnose(Throwable t) {
        String m = chainMessage(t).toLowerCase();
        if (m.contains("insufficient_quota") || m.contains("exceeded your current quota") || m.contains("billing")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Quota ou crédit du fournisseur épuisé (OpenAI exige un crédit prépayé). Utilisez un fournisseur gratuit : Ollama ou Gemini (voir README).");
        }
        if (m.contains("thought_signature")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Gemini refuse l'appel d'outil (signature de réflexion). Reconstruisez le backend avec la dernière version : docker compose up -d --build.");
        }
        if (m.contains("no longer available") || m.contains("is not found for api version") || m.contains("deprecated")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Ce modèle n'est plus disponible chez le fournisseur. Choisissez-en un autre dans LLM_CHAT_MODEL (liste : /v1beta/openai/models).");
        }
        if (m.contains("does not support tools") || m.contains("tool use") && m.contains("not support")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Ce modèle ne gère pas le Tool Calling. Choisissez un modèle compatible (ex. llama3.2, qwen2.5) dans LLM_CHAT_MODEL.");
        }
        if (m.contains("401") || m.contains("invalid_api_key") || m.contains("incorrect api key") || m.contains("unauthorized")
                || m.contains("api key not valid") || m.contains("permission_denied") || m.contains("403")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clé API refusée par le fournisseur : vérifiez LLM_API_KEY.");
        }
        if (m.contains("429") || m.contains("rate limit") || m.contains("resource_exhausted")) {
            return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Limite de débit du fournisseur atteinte (quota gratuit ?). Patientez un instant puis réessayez.");
        }
        if (m.contains("404") || m.contains("model_not_found") || m.contains("not found") || m.contains("does not exist")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Modèle ou adresse introuvable : vérifiez LLM_CHAT_MODEL, LLM_EMBEDDING_MODEL et LLM_BASE_URL. "
                            + "Avec Ollama, le modèle est peut-être encore en téléchargement (docker compose logs ollama-init).");
        }
        if (m.contains("connection refused") || m.contains("connectexception") || m.contains("unknownhost")
                || m.contains("i/o error") || m.contains("connect timed out") || m.contains("no route to host")) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Impossible de joindre le fournisseur d'IA à l'adresse LLM_BASE_URL (Ollama est-il démarré ?).");
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Le fournisseur d'IA a renvoyé une erreur. Consultez les journaux du backend (docker compose logs backend).");
    }

    private static String chainMessage(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; t != null && i < 8; i++, t = t.getCause()) sb.append(t.getClass().getSimpleName()).append(": ").append(t.getMessage()).append(" | ");
        return sb.toString();
    }

    @PreDestroy
    void close() { pool.shutdownNow(); }
}
