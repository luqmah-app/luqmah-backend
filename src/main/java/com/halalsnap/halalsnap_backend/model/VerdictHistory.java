package com.halalsnap.halalsnap_backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Entity
@Table(name = "verdict_history")
public class VerdictHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private ProductStatus previousStatus;

    @Enumerated(EnumType.STRING)
    private ProductStatus newStatus;

    @CreationTimestamp
    private LocalDateTime changedAt;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    // Never serialized: the history endpoint is public and this would expose reviewers' emails.
    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "changed_by_id")
    private AppUser changedBy;
}
