package com.quickpay.role;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "team_members", uniqueConstraints = @UniqueConstraint(columnNames = {"merchantId", "email"}))
public class Member {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String email;
    private String name;
    private String teamRole;
    private String status;
    private String invitedBy;
    @Column(length = 500)
    private String inviteLink;
    private Instant createdAt;
    private Instant joinedAt;
}
