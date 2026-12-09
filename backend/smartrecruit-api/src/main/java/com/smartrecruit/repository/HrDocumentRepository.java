package com.smartrecruit.repository;

import com.smartrecruit.entity.HrDocument;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HrDocumentRepository extends JpaRepository<HrDocument, Long> {
    @EntityGraph(attributePaths = {"uploadedBy"})
    List<HrDocument> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"uploadedBy"})
    List<HrDocument> findByVisibilityOrderByCreatedAtDesc(String visibility);
}
