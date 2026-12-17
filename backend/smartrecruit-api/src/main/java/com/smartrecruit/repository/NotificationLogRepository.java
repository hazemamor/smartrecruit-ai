package com.smartrecruit.repository;

import com.smartrecruit.entity.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    long countByStatusAndCreatedAtAfter(String status, Instant since);

    @Query("select n.type, count(n) from NotificationLog n where n.createdAt >= :since group by n.type order by count(n) desc")
    List<Object[]> countByType(@Param("since") Instant since);
}
