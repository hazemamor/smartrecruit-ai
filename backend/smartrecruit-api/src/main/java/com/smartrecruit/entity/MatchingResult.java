package com.smartrecruit.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Un calcul de matching (Phase 8) : score indicatif, version du modèle, paramètres, critères et limites. */
@Entity
@Table(name = "matching_results")
public class MatchingResult {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    /** Null quand le CV n'a pas de texte exploitable (PDF scanné) : on n'invente pas un zéro. */
    private Integer score;

    @Column(nullable = false, length = 40)
    private String engine;

    @Column(name = "model_version", nullable = false, length = 80)
    private String modelVersion;

    @Column(columnDefinition = "text")
    private String parameters;

    @Column(name = "text_similarity")
    private Double textSimilarity;

    @Column(name = "experience_years")
    private Double experienceYears;

    @Column(name = "required_experience_years")
    private Double requiredExperienceYears;

    @Column(name = "education_detected", length = 60)
    private String educationDetected;

    @Column(name = "required_education", length = 40)
    private String requiredEducation;

    @Column(name = "analysis_limits", columnDefinition = "text")
    private String limits;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "computed_by")
    private User computedBy;

    @Column(name = "computed_at", nullable = false, updatable = false)
    private Instant computedAt;

    @OneToMany(mappedBy = "result", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @BatchSize(size = 50)
    private List<MatchingDetail> details = new ArrayList<>();

    @OneToMany(mappedBy = "result", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @BatchSize(size = 50)
    private List<MatchingSkill> skills = new ArrayList<>();

    public MatchingResult() { }

    public Long getId() { return id; }
    public Application getApplication() { return application; }
    public void setApplication(Application application) { this.application = application; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public String getEngine() { return engine; }
    public void setEngine(String engine) { this.engine = engine; }
    public String getModelVersion() { return modelVersion; }
    public void setModelVersion(String modelVersion) { this.modelVersion = modelVersion; }
    public String getParameters() { return parameters; }
    public void setParameters(String parameters) { this.parameters = parameters; }
    public Double getTextSimilarity() { return textSimilarity; }
    public void setTextSimilarity(Double textSimilarity) { this.textSimilarity = textSimilarity; }
    public Double getExperienceYears() { return experienceYears; }
    public void setExperienceYears(Double experienceYears) { this.experienceYears = experienceYears; }
    public Double getRequiredExperienceYears() { return requiredExperienceYears; }
    public void setRequiredExperienceYears(Double requiredExperienceYears) { this.requiredExperienceYears = requiredExperienceYears; }
    public String getEducationDetected() { return educationDetected; }
    public void setEducationDetected(String educationDetected) { this.educationDetected = educationDetected; }
    public String getRequiredEducation() { return requiredEducation; }
    public void setRequiredEducation(String requiredEducation) { this.requiredEducation = requiredEducation; }
    public String getLimits() { return limits; }
    public void setLimits(String limits) { this.limits = limits; }
    public User getComputedBy() { return computedBy; }
    public void setComputedBy(User computedBy) { this.computedBy = computedBy; }
    public Instant getComputedAt() { return computedAt; }
    public void setComputedAt(Instant computedAt) { this.computedAt = computedAt; }
    public List<MatchingDetail> getDetails() { return details; }
    public List<MatchingSkill> getSkills() { return skills; }
}
