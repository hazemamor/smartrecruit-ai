package com.smartrecruit.ai.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Compatibilité Gemini 3+ (Tool Calling via l'API compatible OpenAI).
 * <p>
 * Les modèles Gemini 3 et suivants refusent (HTTP 400 « missing a thought_signature ») une requête qui renvoie
 * l'historique d'un appel d'outil sans la « signature de réflexion » que Google avait jointe à cet appel.
 * Le client OpenAI de Spring AI ne conserve pas ce champ. Google prévoit une valeur neutre pour ce cas
 * (« skip_thought_signature_validator ») : on l'ajoute, uniquement pour les requêtes envoyées à
 * generativelanguage.googleapis.com. Sans effet sur Ollama, OpenAI ou tout autre fournisseur.
 * Conséquence : le modèle ne ré-utilise pas son raisonnement interne entre deux appels d'outils, ce qui
 * peut légèrement réduire la qualité sur des enchaînements d'outils très longs.
 */
@Slf4j
@Configuration
public class GeminiSignatureConfig {

    private static final String HOST = "generativelanguage.googleapis.com";
    private static final String NEUTRAL_SIGNATURE = "skip_thought_signature_validator";

    private final AtomicBoolean announced = new AtomicBoolean();

    @Bean
    RestClientCustomizer geminiThoughtSignatureCustomizer(ObjectMapper mapper) {
        return builder -> builder.requestInterceptor((request, body, execution) -> {
            byte[] out = body;
            String host = request.getURI().getHost();
            if (host != null && host.endsWith(HOST) && body != null && body.length > 0) {
                out = addSignatures(mapper, body);
            }
            return execution.execute(request, out);
        });
    }

    private byte[] addSignatures(ObjectMapper mapper, byte[] body) {
        try {
            JsonNode root = mapper.readTree(body);
            JsonNode messages = root == null ? null : root.get("messages");
            if (messages == null || !messages.isArray()) return body;
            boolean changed = false;
            for (JsonNode message : messages) {
                JsonNode calls = message.get("tool_calls");
                if (calls == null || !calls.isArray()) continue;
                for (JsonNode call : calls) {
                    if (call instanceof ObjectNode obj && !obj.has("extra_content")) {
                        obj.putObject("extra_content").putObject("google").put("thought_signature", NEUTRAL_SIGNATURE);
                        changed = true;
                    }
                }
            }
            if (!changed) return body;
            if (announced.compareAndSet(false, true)) {
                log.info("Gemini : signature de réflexion neutre ajoutée aux appels d'outils (compatibilité Gemini 3+).");
            }
            return mapper.writeValueAsBytes(root);
        } catch (IOException e) {
            log.warn("Impossible d'ajouter la signature Gemini : {}", e.getMessage());
            return body;
        }
    }
}
