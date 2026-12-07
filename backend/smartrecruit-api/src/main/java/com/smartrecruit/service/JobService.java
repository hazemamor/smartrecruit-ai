package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.*;
import com.smartrecruit.entity.Job;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.JobStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.JobRepository;
import com.smartrecruit.repository.UserRepository;
import com.smartrecruit.security.Access;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class JobService {

    private final JobRepository jobs;
    private final UserRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public Page<JobDto> search(User me, String q, JobStatus status, Pageable pageable) {
        Specification<Job> spec = (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (me.getRole() == Role.CANDIDATE) {
                p.add(cb.equal(root.get("status"), JobStatus.PUBLISHED));   // un candidat ne voit que le publié
            } else {
                if (status != null) p.add(cb.equal(root.get("status"), status));
                if (me.getRole() == Role.RECRUITER) p.add(cb.equal(root.get("createdBy").get("id"), me.getId()));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("title")), like), cb.like(cb.lower(root.get("department")), like),
                        cb.like(cb.lower(root.get("location")), like)));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        return jobs.findAll(spec, pageable).map(Mappers::job);
    }

    @Transactional(readOnly = true)
    public JobDto get(User me, Long id) {
        Job j = find(id);
        if (me.getRole() == Role.CANDIDATE) {
            if (j.getStatus() != JobStatus.PUBLISHED) throw notFound();
        } else {
            Access.requireOwnerOrAdmin(j.getCreatedBy().getId(), me);
        }
        return Mappers.job(j);
    }

    @Transactional
    public JobDto create(User me, JobRequest r) {
        Job j = Job.builder().status(JobStatus.DRAFT).createdBy(users.getReferenceById(me.getId())).build();
        apply(j, r);
        j = jobs.save(j);
        audit.log(me.getEmail(), "JOB_CREATED", "job#" + j.getId());
        return Mappers.job(j);
    }

    @Transactional
    public JobDto update(User me, Long id, JobRequest r) {
        Job j = find(id);
        Access.requireOwnerOrAdmin(j.getCreatedBy().getId(), me);
        if (j.getStatus() == JobStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Une offre clôturée ne peut plus être modifiée.");
        }
        apply(j, r);
        return Mappers.job(j);
    }

    @Transactional
    public JobDto publish(User me, Long id) {
        Job j = find(id);
        Access.requireOwnerOrAdmin(j.getCreatedBy().getId(), me);
        if (j.getStatus() != JobStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une offre en brouillon peut être publiée.");
        }
        if (j.getDeadline() != null && j.getDeadline().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date limite est déjà dépassée.");
        }
        j.setStatus(JobStatus.PUBLISHED);
        j.setPublicationDate(Instant.now());
        audit.log(me.getEmail(), "JOB_PUBLISHED", "job#" + id);
        return Mappers.job(j);
    }

    @Transactional
    public JobDto close(User me, Long id) {
        Job j = find(id);
        Access.requireOwnerOrAdmin(j.getCreatedBy().getId(), me);
        if (j.getStatus() != JobStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une offre publiée peut être clôturée.");
        }
        j.setStatus(JobStatus.CLOSED);
        audit.log(me.getEmail(), "JOB_CLOSED", "job#" + id);
        return Mappers.job(j);
    }

    // ---- helpers ----
    private Job find(Long id) { return jobs.findById(id).orElseThrow(JobService::notFound); }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Offre introuvable.");
    }

    private void apply(Job j, JobRequest r) {
        j.setTitle(r.title().trim());
        j.setDescription(r.description().trim());
        j.setDepartment(blankToNull(r.department()));
        j.setLocation(blankToNull(r.location()));
        j.setContractType(blankToNull(r.contractType()));
        j.setExperienceLevel(blankToNull(r.experienceLevel()));
        j.setEducationLevel(blankToNull(r.educationLevel()));
        j.setDeadline(r.deadline());
        j.getRequiredSkills().clear();
        j.getRequiredSkills().addAll(clean(r.requiredSkills()));
        j.getNiceToHaveSkills().clear();
        j.getNiceToHaveSkills().addAll(clean(r.niceToHaveSkills()));
    }

    private static List<String> clean(List<String> skills) {
        if (skills == null) return List.of();
        return skills.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
