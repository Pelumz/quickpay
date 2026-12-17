package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "merchants")
public class Merchant {
    @Id
    private String merchantId;
    private String businessName;
    private String businessType;
    private String industry;
    private String email;
    private String phone;
    private Long ownerUserId;
    private String ownerName;
    private String status;
    private String kycStatus;
    @Column(length = 500)
    private String kycNote;
    private String rcNumber;
    private String tin;
    @Column(length = 500)
    private String address;
    private String website;
    private String directorName;
    private String directorBvnLast4;
    private boolean bvnVerified;
    private String directorNinLast4;
    private String cacDocumentName;
    private String proofOfAddressName;
    private Instant kycSubmittedAt;
    private Instant kycReviewedAt;
    @Column(unique = true)
    private String referralCode;
    private String referredBy;
    private boolean liveEnabled;
    private String callbackUrl;
    private String webhookUrl;
    private String webhookSecret;
    @Column(length = 400)
    private String ipAllowlist;
    private String paymentChannels;
    private Instant createdAt;
}
