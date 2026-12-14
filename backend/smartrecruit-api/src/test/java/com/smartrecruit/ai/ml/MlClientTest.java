package com.smartrecruit.ai.ml;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MlClientTest {

    private static final String OK = "{\"reference\":\"7\",\"score\":72,\"engine\":\"weighted-tfidf\","
            + "\"modelVersion\":\"weighted-tfidf-1.0.0+abc\",\"criteria\":[{\"key\":\"SKILLS\",\"label\":\"Compétences\","
            + "\"weight\":0.5,\"effectiveWeight\":0.5,\"value\":0.8,\"contribution\":40.0,\"available\":true,\"explanation\":\"ok\"}],"
            + "\"skills\":{\"requiredMatched\":[\"Java\"],\"requiredMissing\":[],\"niceMatched\":[],\"niceMissing\":[]},"
            + "\"textSimilarity\":0.2,\"limits\":[\"indicatif\"],\"parameters\":{\"weightSkills\":0.5},\"inconnu\":1}";

    private HttpServer server;
    private final AtomicReference<String> apiKey = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String payload = OK;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/predict/matching", exchange -> {
            apiKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = payload.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private MlClient client(String url) {
        MlProperties p = new MlProperties();
        p.setBaseUrl(url);
        p.setApiKey("secret");
        p.setTimeoutSeconds(3);
        return new MlClient(RestClient.builder(), p);
    }

    private static MlDtos.MatchRequest request() {
        return new MlDtos.MatchRequest("7", new MlDtos.JobIn("Dev", "desc", List.of("Java"), List.of(), "2 à 4 ans", "Bac+2/3"), "texte du cv");
    }

    @Test
    void sendsCamelCaseContractAndApiKeyThenParsesResponse() {
        MlDtos.MatchResponse r = client("http://127.0.0.1:" + server.getAddress().getPort() + "/").match(request());
        assertEquals(72, r.score());
        assertEquals("weighted-tfidf", r.engine());
        assertEquals(List.of("Java"), r.skills().requiredMatched());
        assertEquals("secret", apiKey.get());
        assertTrue(body.get().contains("\"requiredSkills\""));
        assertTrue(body.get().contains("\"resumeText\":\"texte du cv\""));
    }

    @Test
    void scoreOutsideRangeIsRejected() {
        payload = OK.replace("\"score\":72", "\"score\":150");
        assertThrows(MlUnavailableException.class,
                () -> client("http://127.0.0.1:" + server.getAddress().getPort()).match(request()));
    }

    @Test
    void httpErrorBecomesControlledException() {
        status = 500;
        payload = "{\"detail\":\"boom\"}";
        assertThrows(MlUnavailableException.class,
                () -> client("http://127.0.0.1:" + server.getAddress().getPort()).match(request()));
    }

    @Test
    void unreachableServiceBecomesControlledException() {
        int port = server.getAddress().getPort();
        server.stop(0);
        assertThrows(MlUnavailableException.class, () -> client("http://127.0.0.1:" + port).match(request()));
    }
}
