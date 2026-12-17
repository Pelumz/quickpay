package com.quickpay.common.events;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InboxEventRepository extends JpaRepository<InboxEvent, String> {
    List<InboxEvent> findAllByOrderByReceivedAtDesc(Pageable p);
}
