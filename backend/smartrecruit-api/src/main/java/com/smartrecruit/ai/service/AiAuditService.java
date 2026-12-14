package com.smartrecruit.ai.service;

import com.smartrecruit.ai.AiDtos.AiAuditDto;
import com.smartrecruit.entity.AiAuditLog;
import com.smartrecruit.repository.AiAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Journal des opérations IA (BF-17). Ne stocke ni le contenu des messages ni de données personnelles. */
@Service
@RequiredArgsConstructor
public class AiAuditService {

    private final AiAuditLogRepository repo;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String actor, String kind, String detail, boolean blocked) {
        String d = detail == null ? null : (detail.length() > 300 ? detail.substring(0, 300) : detail);
        repo.save(AiAuditLog.builder().actor(actor).kind(kind).detail(d).blocked(blocked).build());
    }

    @Transactional(readOnly = true)
    public Page<AiAuditDto> list(Pageable pageable) {
        return repo.findAll(pageable).map(a -> new AiAuditDto(a.getId(), a.getActor(), a.getKind(), a.getDetail(),
                a.isBlocked(), a.getCreatedAt()));
    }
}
