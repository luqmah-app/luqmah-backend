package com.halalsnap.halalsnap_backend.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.halalsnap.halalsnap_backend.model.ManufacturerContact;
import com.halalsnap.halalsnap_backend.repository.ManufacturerContactRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class HunterService {

    private static final Logger log = LoggerFactory.getLogger(HunterService.class);

    @Value("${HUNTER_API_KEY:}")
    private String apiKey;

    private final ManufacturerContactRepository contactRepository;
    private final RestClient restClient = RestClient.create();

    public HunterService(ManufacturerContactRepository contactRepository) {
        this.contactRepository = contactRepository;
    }

    /**
     * Finds a role-based contact email (contact@, info@, ...) for a product's company.
     * OpenFoodFacts brands can list several names ("Nutella, Ferrero"), so each is tried in turn.
     * Every company is looked up at most once; results, including "nothing found", are cached.
     */
    public Optional<String> findCompanyEmail(String rawCompany) {
        if (apiKey == null || apiKey.isBlank() || rawCompany == null || rawCompany.isBlank()) {
            return Optional.empty();
        }

        for (String name : rawCompany.split(",")) {
            String company = name.trim();
            if (company.isEmpty()) continue;
            String key = company.toLowerCase();

            Optional<ManufacturerContact> cached = contactRepository.findByCompanyName(key);
            if (cached.isPresent()) {
                if (cached.get().getEmail() != null) {
                    return Optional.of(cached.get().getEmail());
                }
                continue; // looked up before, nothing found
            }

            LookupResult result = lookup(company);
            if (result == LookupResult.ERROR) {
                continue; // don't cache errors (e.g. quota hit), so we can retry later
            }

            ManufacturerContact contact = new ManufacturerContact();
            contact.setCompanyName(key);
            contact.setEmail(result.email);
            contact.setLookedUpAt(LocalDateTime.now());
            contactRepository.save(contact);

            if (result.email != null) {
                return Optional.of(result.email);
            }
        }
        return Optional.empty();
    }

    private LookupResult lookup(String company) {
        try {
            HunterResponse response = restClient.get()
                    .uri("https://api.hunter.io/v2/domain-search?company={company}&type=generic&limit=10", company)
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(HunterResponse.class);

            if (response == null || response.data() == null || response.data().emails() == null) {
                return LookupResult.notFound();
            }

            return response.data().emails().stream()
                    .filter(e -> e.value() != null)
                    .max(Comparator.comparingInt(e -> Objects.requireNonNullElse(e.confidence(), 0)))
                    .map(e -> LookupResult.found(e.value()))
                    .orElse(LookupResult.notFound());
        } catch (Exception e) {
            log.error("Hunter lookup failed for {}: {}", company, e.getMessage());
            return LookupResult.ERROR;
        }
    }

    private static final class LookupResult {
        static final LookupResult ERROR = new LookupResult(null);
        final String email;

        private LookupResult(String email) { this.email = email; }
        static LookupResult found(String email) { return new LookupResult(email); }
        static LookupResult notFound() { return new LookupResult(null); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record HunterResponse(HunterData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record HunterData(List<HunterEmail> emails) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record HunterEmail(String value, String type, Integer confidence) {}
}