package com.smartrecruit.dto;

import com.smartrecruit.enums.*;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Tous les objets de transfert de l'API, regroupés pour garder le projet lisible. */
public final class Dtos {
    private Dtos() { }

    // ---- Utilisateurs & authentification ----
    public record UserDto(Long id, String fullName, String email, Role role, boolean enabled, Instant createdAt) { }

    public record RegisterRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères") String password) { }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) { }
    public record RefreshRequest(@NotBlank String refreshToken) { }
    public record AuthResponse(String accessToken, String refreshToken, UserDto user) { }

    public record CreateUserRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotNull Role role) { }

    public record UpdateUserRequest(@Size(max = 150) String fullName, Role role, Boolean enabled) { }

    // ---- Offres ----
    public record JobRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 10000) String description,
            @Size(max = 120) String department,
            @Size(max = 120) String location,
            @Size(max = 40) String contractType,
            @Size(max = 40) String experienceLevel,
            @Size(max = 60) String educationLevel,
            @Size(max = 30) List<@Size(max = 80) String> requiredSkills,
            @Size(max = 30) List<@Size(max = 80) String> niceToHaveSkills,
            LocalDate deadline) { }

    public record JobDto(Long id, String title, String description, String department, String location,
                         String contractType, String experienceLevel, String educationLevel,
                         List<String> requiredSkills, List<String> niceToHaveSkills,
                         Instant publicationDate, LocalDate deadline, JobStatus status,
                         Long createdById, String createdByName, Instant createdAt) { }

    // ---- Candidatures & CV ----
    public record ApplicationRequest(@NotNull Long jobId, @NotNull Long resumeId, @Size(max = 4000) String coverLetter) { }
    public record StatusRequest(@NotNull ApplicationStatus status) { }

    public record ApplicationDto(Long id, Long jobId, String jobTitle, Long candidateId, String candidateName,
                                 String candidateEmail, Long resumeId, String resumeName,
                                 ApplicationStatus status, String coverLetter, Instant createdAt, Instant updatedAt) { }

    public record ResumeDto(Long id, String originalName, long sizeBytes, int version, Instant uploadedAt) { }

    // ---- Entretiens ----
    public record InterviewRequest(
            @NotNull Long applicationId,
            @NotNull @Future(message = "La date doit être dans le futur") Instant scheduledAt,
            @NotBlank @Size(max = 30) String format,
            @Size(max = 255) String location) { }

    public record InterviewStatusRequest(@NotNull InterviewStatus status) { }

    public record EvaluationRequest(
            @NotNull @Min(0) @Max(10) Integer score,
            @Size(max = 4000) String notes,
            @Size(max = 4000) String evaluation) { }

    public record InterviewDto(Long id, Long applicationId, String candidateName, String jobTitle,
                               Instant scheduledAt, String format, String location, InterviewStatus status,
                               Integer score, String notes, String evaluation) { }

    // ---- Dashboard & audit ----
    public record DashboardDto(long activeJobs, long totalApplications, long upcomingInterviews, long resumes,
                               Long usersCount, Map<String, Long> applicationsByStatus) { }

    public record AuditDto(Long id, String actor, String action, String target, Instant createdAt) { }
}
