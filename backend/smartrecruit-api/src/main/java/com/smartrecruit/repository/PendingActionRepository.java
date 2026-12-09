package com.smartrecruit.repository;

import com.smartrecruit.entity.PendingAction;
import com.smartrecruit.enums.PendingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PendingActionRepository extends JpaRepository<PendingAction, Long> {
    Optional<PendingAction> findByIdAndUserId(Long id, Long userId);
    List<PendingAction> findByUserIdAndStatusAndExpiresAtAfterOrderByIdDesc(Long userId, PendingStatus status, Instant now);
}
