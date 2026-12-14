package com.smartrecruit.repository;

import com.smartrecruit.entity.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findBySessionIdOrderByIdAsc(Long sessionId);
    List<ChatMessage> findBySessionIdOrderByIdDesc(Long sessionId, Pageable pageable);
}
