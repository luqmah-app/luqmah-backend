package com.halalsnap.halalsnap_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class OpenFoodFactsResponse {
    private ProductData product;

    @Data
    public static class ProductData {
        @JsonProperty("product_name")
        private String productName;

        @JsonProperty("ingredients_text")
        private String ingredientsText;

        private String brands;
    }
}
