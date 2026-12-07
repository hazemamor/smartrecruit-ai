package com.smartrecruit.mapper;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.*;

import java.util.List;

/** Conversions entité -> DTO. À appeler à l'intérieur d'une transaction (relations LAZY). */
public final class Mappers {
    private Mappers() { }

    public static UserDto user(User u) {
        return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.isEnabled(), u.getCreatedAt());
    }

    public static JobDto job(Job j) {
        return new JobDto(j.getId(), j.getTitle(), j.getDescription(), j.getDepartment(), j.getLocation(),
                j.getContractType(), j.getExperienceLevel(), j.getEducationLevel(),
                List.copyOf(j.getRequiredSkills()), List.copyOf(j.getNiceToHaveSkills()),
                j.getPublicationDate(), j.getDeadline(), j.getStatus(),
                j.getCreatedBy().getId(), j.getCreatedBy().getFullName(), j.getCreatedAt());
    }

    public static ResumeDto resume(Resume r) {
        return new ResumeDto(r.getId(), r.getOriginalName(), r.getSizeBytes(), r.getVersion(), r.getUploadedAt());
    }

    public static ApplicationDto application(Application a) {
        Resume r = a.getResume();
        return new ApplicationDto(a.getId(), a.getJob().getId(), a.getJob().getTitle(),
                a.getCandidate().getId(), a.getCandidate().getFullName(), a.getCandidate().getEmail(),
                r == null ? null : r.getId(), r == null ? null : r.getOriginalName(),
                a.getStatus(), a.getCoverLetter(), a.getCreatedAt(), a.getUpdatedAt());
    }

    public static InterviewDto interview(Interview i) {
        Application a = i.getApplication();
        return new InterviewDto(i.getId(), a.getId(), a.getCandidate().getFullName(), a.getJob().getTitle(),
                i.getScheduledAt(), i.getFormat(), i.getLocation(), i.getStatus(), i.getScore(),
                i.getNotes(), i.getEvaluation());
    }

    public static AuditDto audit(AuditLog l) {
        return new AuditDto(l.getId(), l.getActor(), l.getAction(), l.getTarget(), l.getCreatedAt());
    }
}
