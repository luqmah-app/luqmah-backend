package com.halalsnap.halalsnap_backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Value("${RESEND_API_KEY}")
    private String resendApiKey;

    @Value("${RESEND_FROM_EMAIL}")
    private String fromEmail;

    @Value("${inbound.email.domain}")
    private String inboundEmailDomain;

    @Value("${resend.api.url}")
    private String resendApiUrl;

    private final RestClient restClient = RestClient.create();

    public boolean sendEmail(String toEmail, String subject, String body) {
        return sendEmail(toEmail, subject, body, null);
    }

    public boolean sendEmail(String toEmail, String subject, String body, String replyToEmail) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("from", fromEmail);
        payload.put("to", List.of(toEmail));
        payload.put("subject", subject);
        payload.put("text", body);
        if (replyToEmail != null) {
            payload.put("reply_to", replyToEmail);
        }

        try {
            restClient.post()
                    .uri(resendApiUrl + "/emails")
                    .header("Authorization", "Bearer " + resendApiKey)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.error("Email sending failed: {}", e.getMessage());
            return false;
        }
    }

    // Local part carries the product id back through Resend's Inbound webhook.
    public String buildReplyToAddress(Long productId) {
        return "product-" + productId + "@" + inboundEmailDomain;
    }

    public String buildManufacturerEmail(String productName, String company, List<String> flaggedIngredients) {
        StringBuilder ingredientLines = new StringBuilder();
        if (flaggedIngredients != null && !flaggedIngredients.isEmpty()) {
            for (String ingredient : flaggedIngredients) {
                ingredientLines.append("  - ").append(ingredient).append("\n");
            }
        } else {
            ingredientLines.append("  - (specific ingredients requiring clarification)\n");
        }

        String companyName = (company != null && !company.isEmpty()) ? company : "team";

        return "Dear " + companyName + " team,\n\n"
                + "We're reaching out on behalf of Luqmah, a service that helps Muslim consumers verify the halal status of food products.\n\n"
                + "We're currently reviewing " + productName + " and would appreciate clarification on the source and processing of the following ingredient(s):\n\n"
                + ingredientLines
                + "\n"
                + "Specifically, we'd like to know whether these ingredients are derived from animal, plant, or synthetic sources, and if animal-derived, the method of processing.\n\n"
                + "Thank you for your time and transparency.\n\n"
                + "Best regards,\n"
                + "The Luqmah Team";
    }
}