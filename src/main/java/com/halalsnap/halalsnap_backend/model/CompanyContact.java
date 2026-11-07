package com.halalsnap.halalsnap_backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Entity
@Table(name = "company_contacts",
        uniqueConstraints = @UniqueConstraint(columnNames = {"company_name", "market"}))
public class CompanyContact {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // normalized brand or company name (lowercase, trimmed), e.g. "ferrero"
    @Column(name = "company_name", nullable = false)
    private String companyName;

    // always "US" now (the app is US-only); kept so existing rows and the unique key still match
    @Column(name = "market", length = 2)
    private String market;

    // on a HUNTER row, null means Hunter found nothing usable
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ContactSource source;

    // HUNTER rows only; MANUAL rows are always trusted
    private Integer score;

    private LocalDateTime updatedAt;
}