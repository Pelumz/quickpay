package com.quickpay.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findTop100ByMerchantIdAndChannelOrderByIdDesc(String merchantId, String channel);

    List<Message> findTop200ByMerchantIdAndChannelNotOrderByIdDesc(String merchantId, String channel);

    List<Message> findTop300ByOrderByIdDesc();

    List<Message> findTop50ByRecipientIgnoreCaseOrderByIdDesc(String recipient);

    long countByMerchantIdAndChannelAndReadFlagFalse(String merchantId, String channel);
}
