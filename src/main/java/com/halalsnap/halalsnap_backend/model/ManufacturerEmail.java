package com.halalsnap.halalsnap_backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Entity
@Table(name = "manufacturer_emails")
public class ManufacturerEmail {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    @Enumerated(EnumType.STRING)
    private EmailType emailType;

    private String subject;

    @Column(columnDefinition = "TEXT")
    private String body;

    private LocalDateTime sentAt;
    private LocalDateTime receivedAt;

    // Resend's id for an incoming reply, so a retried webhook isn't saved twice
    @Column(unique = true)
    private String resendEmailId;

    // Incoming replies only: the AI's suggested verdict, which a human must review before it applies.
    @Enumerated(EnumType.STRING)
    private ProductStatus suggestedStatus;

    @Column(columnDefinition = "TEXT")
    private String suggestedReason;

    @Enumerated(EnumType.STRING)
    private ReviewStatus reviewStatus;

    private String reviewedBy;
    private LocalDateTime reviewedAt;
}
