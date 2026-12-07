package com.smartrecruit.repository;

import com.smartrecruit.entity.Resume;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResumeRepository extends JpaRepository<Resume, Long> {
    List<Resume> findByOwnerIdOrderByUploadedAtDesc(Long ownerId);
    long countByOwnerId(Long ownerId);
}
