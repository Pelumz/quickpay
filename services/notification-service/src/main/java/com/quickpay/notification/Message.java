package com.quickpay.notification;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "messages", indexes = {@Index(columnList = "merchantId"), @Index(columnList = "recipient")})
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String channel;
    private String merchantId;
    private String recipient;
    private String template;
    @Column(length = 300)
    private String subject;
    @Column(length = 3000)
    private String body;
    private String provider;
    private String status;
    private boolean readFlag;
    private String eventId;
    private Instant createdAt;
}
