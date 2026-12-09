package com.smartrecruit.ai;

import com.smartrecruit.ai.service.MatchingService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingServiceTest {

    private final MatchingService service = new MatchingService();

    @Test
    void computesWeightedScoreAndListsMissingSkills() {
        var r = service.compute(List.of("Java", "Spring Boot", "Angular", "PostgreSQL"), List.of("Docker", "Git"),
                "Ingénieur : Java 21, Spring-Boot, Postgres, Docker.");
        assertThat(r.requiredMatched()).containsExactly("Java", "Spring Boot", "PostgreSQL");   // synonyme postgres
        assertThat(r.requiredMissing()).containsExactly("Angular");
        assertThat(r.niceMatched()).containsExactly("Docker");
        assertThat(r.score()).isEqualTo(69);   // 0.75 * (3/4) + 0.25 * (1/2) = 0,6875 -> 69
    }

    @Test
    void doesNotMatchSkillInsideAnotherWord() {
        var r = service.compute(List.of("Java"), List.of(), "Développeur JavaScript confirmé");
        assertThat(r.requiredMissing()).containsExactly("Java");
        assertThat(r.score()).isZero();
    }

    @Test
    void noScoreWhenResumeHasNoText() {
        var r = service.compute(List.of("Java"), List.of(), "  ");
        assertThat(r.score()).isNull();
        assertThat(r.limits()).anyMatch(l -> l.contains("score non calculé"));
    }
}
