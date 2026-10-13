package com.halalsnap.halalsnap_backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Entity
@Table(name = "manufacturer_contacts")
public class ManufacturerContact {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // normalized company name (lowercase, trimmed), one row per company
    @Column(unique = true, nullable = false)
    private String companyName;

    // null means we looked it up and Hunter found nothing
    private String email;

    private LocalDateTime lookedUpAt;
}