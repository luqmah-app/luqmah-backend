package com.halalsnap.halalsnap_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class ResendWebhookEvent {
    private String type;
    private EventData data;

    @Data
    public static class EventData {
        @JsonProperty("email_id")
        private String emailId;
    }
}
