package com.smartrecruit.ai.guard;

import com.smartrecruit.ai.config.AiProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Limite le nombre de requêtes IA par utilisateur sur une minute glissante (maîtrise des coûts et des abus). */
@Component
public class AiRateLimiter {

    private final Map<Long, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final int limit;

    @Autowired
    public AiRateLimiter(AiProperties props) { this(props.getRequestsPerMinute()); }

    public AiRateLimiter(int limitPerMinute) { this.limit = limitPerMinute; }

    public void check(Long userId) {
        long now = System.currentTimeMillis();
        long cutoff = now - 60_000;
        Deque<Long> q = hits.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst() < cutoff) q.pollFirst();
            if (q.size() >= limit) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Trop de requêtes IA. Patientez une minute avant de réessayer.");
            }
            q.addLast(now);
        }
    }
}
