package com.smartrecruit.repository;

import com.smartrecruit.entity.Application;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {

    @Override
    @EntityGraph(attributePaths = {"job", "candidate", "resume"})
    Page<Application> findAll(Specification<Application> spec, Pageable pageable);

    boolean existsByCandidateIdAndJobId(Long candidateId, Long jobId);
    boolean existsByResumeIdAndJobCreatedById(Long resumeId, Long recruiterId);

    long countByCandidateId(Long candidateId);
    long countByJobCreatedById(Long recruiterId);
    long countByJobCreatedByIdAndResumeIsNotNull(Long recruiterId);

    @Query("select a.status, count(a) from Application a group by a.status")
    List<Object[]> countAllByStatus();

    @Query("select a.status, count(a) from Application a where a.job.createdBy.id = :uid group by a.status")
    List<Object[]> countByStatusForRecruiter(@Param("uid") Long uid);

    @Query("select a.status, count(a) from Application a where a.candidate.id = :uid group by a.status")
    List<Object[]> countByStatusForCandidate(@Param("uid") Long uid);
}
