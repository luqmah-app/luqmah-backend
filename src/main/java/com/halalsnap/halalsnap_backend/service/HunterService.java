package com.halalsnap.halalsnap_backend.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

@Service
public class HunterService {

    private static final Logger log = LoggerFactory.getLogger(HunterService.class);

    @Value("${HUNTER_API_KEY:}")
    private String apiKey;

    private final RestClient restClient = RestClient.create();

    public boolean isEnabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Generic (role-based) emails Hunter knows for a company name.
     * Returns empty on failure or when no key is set, so callers don't cache a failed lookup.
     */
    public Optional<List<HunterEmail>> findGenericEmails(String company) {
        if (!isEnabled() || company == null || company.isBlank()) {
            return Optional.empty();
        }
        try {
            HunterResponse response = restClient.get()
                    .uri("https://api.hunter.io/v2/domain-search?company={company}&type=generic&limit=10", company)
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(HunterResponse.class);

            if (response == null || response.data() == null || response.data().emails() == null) {
                return Optional.of(List.of());
            }
            return Optional.of(response.data().emails());
        } catch (Exception e) {
            log.error("Hunter lookup failed for {}: {}", company, e.getMessage());
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HunterEmail(String value, String type, Integer confidence,
                              String department, Verification verification) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Verification(String status) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record HunterResponse(HunterData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record HunterData(List<HunterEmail> emails) {}
}