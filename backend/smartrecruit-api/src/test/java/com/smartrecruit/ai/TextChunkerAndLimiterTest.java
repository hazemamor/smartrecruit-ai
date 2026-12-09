package com.smartrecruit.ai;

import com.smartrecruit.ai.guard.AiRateLimiter;
import com.smartrecruit.ai.rag.TextChunker;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextChunkerAndLimiterTest {

    @Test
    void splitsLongTextIntoBoundedOverlappingChunks() {
        String para = ("mot ".repeat(120)).trim();                // ~480 caractères
        String text = para + "\n\n" + para + "\n\n" + para + "\n\n" + para;
        var chunks = new TextChunker().split(text, 1000, 150);
        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allMatch(c -> c.length() <= 1100);
    }

    @Test
    void hardSplitsAParagraphLongerThanTheLimit() {
        var chunks = new TextChunker().split("x ".repeat(2000), 1000, 100);
        assertThat(chunks.size()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void limiterRejectsTheRequestOverTheLimit() {
        var limiter = new AiRateLimiter(2);
        limiter.check(1L);
        limiter.check(1L);
        assertThatThrownBy(() -> limiter.check(1L)).isInstanceOf(ResponseStatusException.class);
        limiter.check(2L);   // un autre utilisateur n'est pas affecté
    }
}
