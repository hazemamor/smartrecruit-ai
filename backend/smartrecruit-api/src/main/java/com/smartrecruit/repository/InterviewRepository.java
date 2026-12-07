package com.smartrecruit.repository;

import com.smartrecruit.entity.Interview;
import com.smartrecruit.enums.InterviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface InterviewRepository extends JpaRepository<Interview, Long> {

    Page<Interview> findByApplicationCandidateId(Long candidateId, Pageable pageable);
    Page<Interview> findByApplicationJobCreatedById(Long recruiterId, Pageable pageable);

    long countByStatusAndScheduledAtAfter(InterviewStatus status, Instant after);
    long countByApplicationCandidateIdAndStatusAndScheduledAtAfter(Long candidateId, InterviewStatus status, Instant after);
    long countByApplicationJobCreatedByIdAndStatusAndScheduledAtAfter(Long recruiterId, InterviewStatus status, Instant after);
}
