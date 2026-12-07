package com.smartrecruit.entity;

import com.smartrecruit.enums.JobStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "jobs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Job {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(length = 120) private String department;
    @Column(length = 120) private String location;
    @Column(name = "contract_type", length = 40) private String contractType;
    @Column(name = "experience_level", length = 40) private String experienceLevel;
    @Column(name = "education_level", length = 60) private String educationLevel;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "job_required_skills", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "skill", length = 80)
    @Builder.Default
    private List<String> requiredSkills = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "job_nice_skills", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "skill", length = 80)
    @Builder.Default
    private List<String> niceToHaveSkills = new ArrayList<>();

    @Column(name = "publication_date")
    private Instant publicationDate;

    private LocalDate deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
