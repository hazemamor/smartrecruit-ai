package com.smartrecruit.repository;

import com.smartrecruit.entity.MatchingResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MatchingResultRepository extends JpaRepository<MatchingResult, Long> {

    Optional<MatchingResult> findFirstByApplicationIdOrderByIdDesc(Long applicationId);

    Page<MatchingResult> findByApplicationId(Long applicationId, Pageable pageable);

    /** Dernier résultat de chaque candidature d'une offre (classement). */
    @EntityGraph(attributePaths = {"application", "application.candidate", "application.job"})
    @Query("select r from MatchingResult r where r.application.job.id = :jobId "
            + "and r.id = (select max(r2.id) from MatchingResult r2 where r2.application.id = r.application.id)")
    List<MatchingResult> findLatestByJob(@Param("jobId") Long jobId);
}
