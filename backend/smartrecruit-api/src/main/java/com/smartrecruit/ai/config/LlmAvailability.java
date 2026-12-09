package com.smartrecruit.ai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Indique si un fournisseur LLM est réellement configuré (clé API renseignée). */
@Component
public class LlmAvailability {

    private final boolean configured;
    private final String chatModel;
    private final String embeddingModel;

    public LlmAvailability(@Value("${spring.ai.openai.api-key:}") String apiKey,
                           @Value("${spring.ai.openai.chat.options.model:}") String chatModel,
                           @Value("${spring.ai.openai.embedding.options.model:}") String embeddingModel) {
        this.configured = apiKey != null && !apiKey.isBlank() && !"not-configured".equals(apiKey);
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
    }

    public boolean configured() { return configured; }
    public String chatModel() { return chatModel; }
    public String embeddingModel() { return embeddingModel; }

    public void require() {
        if (!configured) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "L'assistant IA n'est pas configuré. Demandez à l'administrateur de renseigner LLM_API_KEY.");
        }
    }
}
