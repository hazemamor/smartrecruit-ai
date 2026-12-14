package com.smartrecruit.ai.ml;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Objets de transfert de l'API de matching exposée au frontend Angular. */
public final class MatchingDtos {
    private MatchingDtos() { }

    public record MatchRequestDto(@NotNull Long applicationId) { }

    public record CriterionDto(String key, String label, double weight, Double effectiveWeight, Double value,
                               Double contribution, boolean available, String explanation) { }

    public record SkillSetDto(List<String> requiredMatched, List<String> requiredMissing,
                              List<String> niceMatched, List<String> niceMissing) { }

    public record MatchingResultDto(Long id, Long applicationId, String candidateName, Long jobId, String jobTitle,
                                    Integer score, String engine, String modelVersion, Instant computedAt,
                                    List<CriterionDto> criteria, SkillSetDto skills, Double textSimilarity,
                                    Double experienceYears, Double requiredExperienceYears,
                                    String educationDetected, String requiredEducation,
                                    List<String> limits, Map<String, Object> parameters) { }

    public record JobMatchingDto(Long jobId, String jobTitle, int totalApplications, int analyzed,
                                 List<MatchingResultDto> results) { }

    public record MlStatusDto(boolean reachable, String engine, String modelVersion, Double similarityReference,
                              boolean tfidfFitted, Map<String, Double> weights, Map<String, Object> metrics,
                              List<String> notes) { }
}
