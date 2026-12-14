package com.smartrecruit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Détail d'un critère du score (compétences, expérience, formation, projets) avec son explication. */
@Entity
@Table(name = "matching_details")
public class MatchingDetail {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "result_id", nullable = false)
    private MatchingResult result;

    @Column(nullable = false, length = 20)
    private String criterion;

    @Column(nullable = false, length = 60)
    private String label;

    @Column(nullable = false)
    private double weight;

    @Column(name = "effective_weight")
    private Double effectiveWeight;

    @Column(name = "crit_value")
    private Double value;

    private Double contribution;

    @Column(nullable = false)
    private boolean available;

    @Column(nullable = false, length = 500)
    private String explanation;

    public MatchingDetail() { }

    public Long getId() { return id; }
    public MatchingResult getResult() { return result; }
    public void setResult(MatchingResult result) { this.result = result; }
    public String getCriterion() { return criterion; }
    public void setCriterion(String criterion) { this.criterion = criterion; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public double getWeight() { return weight; }
    public void setWeight(double weight) { this.weight = weight; }
    public Double getEffectiveWeight() { return effectiveWeight; }
    public void setEffectiveWeight(Double effectiveWeight) { this.effectiveWeight = effectiveWeight; }
    public Double getValue() { return value; }
    public void setValue(Double value) { this.value = value; }
    public Double getContribution() { return contribution; }
    public void setContribution(Double contribution) { this.contribution = contribution; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
}
