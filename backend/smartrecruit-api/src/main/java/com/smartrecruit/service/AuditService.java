package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.AuditDto;
import com.smartrecruit.entity.AuditLog;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Traçabilité des actions sensibles (BF-17). Aucune donnée personnelle superflue n'est stockée. */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository repo;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String actor, String action, String target) {
        repo.save(AuditLog.builder().actor(actor).action(action).target(target).build());
    }

    @Transactional(readOnly = true)
    public Page<AuditDto> list(Pageable pageable) {
        return repo.findAll(pageable).map(Mappers::audit);
    }
}
