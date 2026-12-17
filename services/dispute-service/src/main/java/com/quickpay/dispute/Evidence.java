package com.quickpay.dispute;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "dispute_evidence")
public class Evidence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String disputeRef;
    private String fileName;
    private String contentType;
    @Lob
    @Column(columnDefinition = "text")
    private String dataUrl;
    private String uploadedBy;
    private Instant createdAt;
}
