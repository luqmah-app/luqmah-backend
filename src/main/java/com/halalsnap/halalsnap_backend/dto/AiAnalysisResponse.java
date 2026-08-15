package com.halalsnap.halalsnap_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
public class AiAnalysisResponse {
    private String verdict;
    private String reason;

    @JsonProperty("flagged_ingredients")
    private List<String> flaggedIngredients;
}