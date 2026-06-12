package com.halalsnap.halalsnap_backend.dto;

import lombok.Data;
import java.util.List;

@Data
public class AiAnalysisResponse {
    private String verdict;
    private String reason;
    private List<String> flaggedIngredients;
}