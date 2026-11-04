package com.halalsnap.halalsnap_backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@Entity
@Table(name = "ingredient_rules")
public class IngredientRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String ingredient;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    private String category;

    @Column(columnDefinition = "TEXT")
    private String condition;

    @Column(columnDefinition = "TEXT")
    private String reason;

    // shown with the verdict when this ingredient is present, e.g. a madhhab difference
    @Column(columnDefinition = "TEXT")
    private String disclaimer;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ingredient_rule_aliases", joinColumns = @JoinColumn(name = "rule_id"))
    @Column(name = "alias")
    private List<String> aliases;
}