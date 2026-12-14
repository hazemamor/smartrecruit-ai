package com.smartrecruit.ai.ml;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.function.Supplier;

/** Client HTTP du microservice FastAPI (délais d'attente, clé d'API, erreurs contrôlées). Jamais de texte de CV dans les journaux. */
@Component
public class MlClient {

    private static final Logger log = LoggerFactory.getLogger(MlClient.class);

    private final RestClient http;

    public MlClient(RestClient.Builder builder, MlProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3_000);
        factory.setReadTimeout(Math.max(1, props.getTimeoutSeconds()) * 1_000);
        String base = props.getBaseUrl() == null ? "" : props.getBaseUrl().trim().replaceAll("/+$", "");
        String key = props.getApiKey() == null ? "" : props.getApiKey().trim();
        RestClient.Builder b = builder.baseUrl(base).requestFactory(factory);
        if (!key.isEmpty()) b = b.defaultHeader("X-API-Key", key);
        this.http = b.build();
    }

    public MlDtos.MatchResponse match(MlDtos.MatchRequest request) {
        MlDtos.MatchResponse r = call("matching", () -> http.post().uri("/predict/matching")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(MlDtos.MatchResponse.class));
        return requireValid(r);
    }

    public MlDtos.BatchResponse batch(MlDtos.BatchRequest request) {
        MlDtos.BatchResponse r = call("batch", () -> http.post().uri("/predict/batch")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(MlDtos.BatchResponse.class));
        if (r == null || r.results() == null) throw new MlUnavailableException("Réponse invalide du service ML (batch).");
        r.results().forEach(MlClient::requireValid);
        return r;
    }

    public MlDtos.ModelInfo info() {
        MlDtos.ModelInfo i = call("model/info", () -> http.get().uri("/model/info").retrieve().body(MlDtos.ModelInfo.class));
        if (i == null) throw new MlUnavailableException("Réponse invalide du service ML (model/info).");
        return i;
    }

    /** Un score hors de [0, 100] ou une réponse incomplète ne doivent jamais atteindre la base ni l'écran. */
    static MlDtos.MatchResponse requireValid(MlDtos.MatchResponse r) {
        if (r == null || isBlank(r.engine()) || isBlank(r.modelVersion()) || r.criteria() == null
                || r.skills() == null || r.limits() == null
                || (r.score() != null && (r.score() < 0 || r.score() > 100))) {
            throw new MlUnavailableException("Réponse invalide du service ML.");
        }
        return r;
    }

    private <T> T call(String what, Supplier<T> action) {
        try {
            return action.get();
        } catch (RestClientResponseException e) {
            log.warn("Service ML : HTTP {} sur {}", e.getStatusCode().value(), what);
            throw new MlUnavailableException("Le service ML a répondu HTTP " + e.getStatusCode().value() + " (" + what + ").", e);
        } catch (RestClientException e) {
            log.warn("Service ML injoignable ou trop lent ({}) : {}", what, e.getClass().getSimpleName());
            throw new MlUnavailableException("Service ML injoignable ou trop lent (" + what + ").", e);
        }
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
