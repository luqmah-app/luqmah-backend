package com.halalsnap.halalsnap_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class EmailDraftResponse {
    @JsonProperty("email_body")
    private String emailBody;
}
