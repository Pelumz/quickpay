package com.quickpay.auth;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "users")
public class UserAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false)
    private String email;
    private String passwordHash;
    private String firstName;
    private String lastName;
    private String phone;
    private String role;
    private String merchantId;
    private String teamRole;
    private String status;
    private String inviteToken;
    @Column(length = 500)
    private String closureReason;
    private Instant closureRequestedAt;
    private Instant lastLoginAt;
    private Instant createdAt;

    public String fullName() {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }
}
