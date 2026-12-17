package com.quickpay.common.events;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {
    List<OutboxEvent> findByStatusInAndCreatedAtBeforeAndAttemptsLessThan(List<String> status, Instant before, int attempts);

    List<OutboxEvent> findAllByOrderByCreatedAtDesc(Pageable p);
}
