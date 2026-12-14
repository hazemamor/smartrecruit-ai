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

/** Une compétence de l'offre et son statut (trouvée / manquante) dans le CV pour un calcul donné. */
@Entity
@Table(name = "matching_skills")
public class MatchingSkill {

    public static final String REQUIRED = "REQUIRED";
    public static final String NICE = "NICE";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "result_id", nullable = false)
    private MatchingResult result;

    @Column(nullable = false, length = 80)
    private String skill;

    @Column(nullable = false, length = 10)
    private String kind;

    @Column(nullable = false)
    private boolean matched;

    public MatchingSkill() { }

    public MatchingSkill(MatchingResult result, String skill, String kind, boolean matched) {
        this.result = result; this.skill = skill; this.kind = kind; this.matched = matched;
    }

    public Long getId() { return id; }
    public MatchingResult getResult() { return result; }
    public String getSkill() { return skill; }
    public String getKind() { return kind; }
    public boolean isMatched() { return matched; }
}
