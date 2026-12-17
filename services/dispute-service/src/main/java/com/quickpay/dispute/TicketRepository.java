package com.quickpay.dispute;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    Optional<Ticket> findByTicketRef(String ref);

    List<Ticket> findByMerchantIdOrderByIdDesc(String merchantId);

    List<Ticket> findAllByOrderByIdDesc();
}
