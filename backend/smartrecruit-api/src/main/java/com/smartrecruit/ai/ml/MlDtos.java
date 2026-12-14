package com.smartrecruit.ai.ml;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

/** Contrat JSON (camelCase) du microservice FastAPI : voir ml-service/app/schemas.py. */
public final class MlDtos {
    private MlDtos() { }

    // ---- requêtes ----
    public record JobIn(String title, String description, List<String> requiredSkills, List<String> niceToHaveSkills,
                        String experienceLevel, String educationLevel) { }

    public record MatchRequest(String reference, JobIn job, String resumeText) { }

    public record BatchItem(String reference, String resumeText) { }

    public record BatchRequest(JobIn job, List<BatchItem> items) { }

    // ---- réponses ----
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Criterion(String key, String label, double weight, Double effectiveWeight, Double value,
                            Double contribution, boolean available, String explanation) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Skills(List<String> requiredMatched, List<String> requiredMissing,
                         List<String> niceMatched, List<String> niceMissing) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MatchResponse(String reference, Integer score, String engine, String modelVersion,
                                List<Criterion> criteria, Skills skills, Double textSimilarity,
                                Double experienceYearsDetected, Double requiredExperienceYears,
                                String educationDetected, String requiredEducation, List<String> limits,
                                Map<String, Object> parameters) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BatchResponse(String modelVersion, List<MatchResponse> results) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModelInfo(String engine, String serviceVersion, String modelVersion, Map<String, Double> weights,
                            Double similarityReference, boolean tfidfFitted, String trainedAt,
                            Map<String, Object> dataset, Map<String, Object> metrics, List<String> notes) { }
}
