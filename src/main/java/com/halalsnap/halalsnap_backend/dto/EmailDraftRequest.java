package com.halalsnap.halalsnap_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class EmailDraftRequest {
    @JsonProperty("product_name")
    private String productName;

    private String company;

    @JsonProperty("flagged_ingredients")
    private List<String> flaggedIngredients;
}
