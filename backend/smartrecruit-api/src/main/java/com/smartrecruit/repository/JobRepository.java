package com.smartrecruit.repository;

import com.smartrecruit.entity.Job;
import com.smartrecruit.enums.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    @Override
    @EntityGraph(attributePaths = {"createdBy"})
    Page<Job> findAll(Specification<Job> spec, Pageable pageable);

    long countByStatus(JobStatus status);
    long countByStatusAndCreatedById(JobStatus status, Long creatorId);
}
