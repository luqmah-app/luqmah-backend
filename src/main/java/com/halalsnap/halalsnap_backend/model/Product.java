package com.halalsnap.halalsnap_backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // unique so two scans of a new barcode at once can't create two rows
    @Column(unique = true)
    private String barcode;
    private String name;
    private String company;
    private String manufacturerEmail;

    @Column(columnDefinition = "TEXT")
    private String ingredients;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    @Column(columnDefinition = "TEXT")
    private String verdictReason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_flagged_ingredients", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "ingredient")
    private List<String> flaggedIngredients;

    // notes from matched rules, e.g. the Hanafi note on shellfish; shown with the verdict
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_disclaimers", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "disclaimer", columnDefinition = "TEXT")
    private List<String> disclaimers;

    @Enumerated(EnumType.STRING)
    private DataSource dataSource;

    // true when the verdict has expired and is being re-checked (last-known verdict still shown)
    private boolean reVerifying = false;

    private LocalDateTime expiresAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}