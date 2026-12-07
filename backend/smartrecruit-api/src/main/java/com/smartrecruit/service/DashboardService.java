package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.DashboardDto;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.InterviewStatus;
import com.smartrecruit.enums.JobStatus;
import com.smartrecruit.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Indicateurs calculés à partir des données réelles et limités aux droits de l'utilisateur. */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final JobRepository jobs;
    private final ApplicationRepository applications;
    private final InterviewRepository interviews;
    private final ResumeRepository resumes;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public DashboardDto overview(User me) {
        Instant now = Instant.now();
        long activeJobs, totalApps, upcoming, resumeCount;
        Long usersCount = null;
        List<Object[]> byStatus;

        switch (me.getRole()) {
            case ADMIN -> {
                activeJobs = jobs.countByStatus(JobStatus.PUBLISHED);
                totalApps = applications.count();
                upcoming = interviews.countByStatusAndScheduledAtAfter(InterviewStatus.SCHEDULED, now);
                resumeCount = resumes.count();
                usersCount = users.count();
                byStatus = applications.countAllByStatus();
            }
            case RECRUITER -> {
                activeJobs = jobs.countByStatusAndCreatedById(JobStatus.PUBLISHED, me.getId());
                totalApps = applications.countByJobCreatedById(me.getId());
                upcoming = interviews.countByApplicationJobCreatedByIdAndStatusAndScheduledAtAfter(me.getId(), InterviewStatus.SCHEDULED, now);
                resumeCount = applications.countByJobCreatedByIdAndResumeIsNotNull(me.getId());
                byStatus = applications.countByStatusForRecruiter(me.getId());
            }
            default -> {
                activeJobs = jobs.countByStatus(JobStatus.PUBLISHED);
                totalApps = applications.countByCandidateId(me.getId());
                upcoming = interviews.countByApplicationCandidateIdAndStatusAndScheduledAtAfter(me.getId(), InterviewStatus.SCHEDULED, now);
                resumeCount = resumes.countByOwnerId(me.getId());
                byStatus = applications.countByStatusForCandidate(me.getId());
            }
        }

        // Tous les statuts sont présents (même à 0) et dans l'ordre du pipeline.
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus s : ApplicationStatus.values()) counts.put(s, 0L);
        for (Object[] row : byStatus) counts.put((ApplicationStatus) row[0], (Long) row[1]);
        Map<String, Long> ordered = new LinkedHashMap<>();
        counts.forEach((k, v) -> ordered.put(k.name(), v));

        return new DashboardDto(activeJobs, totalApps, upcoming, resumeCount, usersCount, ordered);
    }
}
