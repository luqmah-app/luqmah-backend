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

    /** Sends the plain text plus the same text in the branded HTML layout. */
    public boolean sendEmail(String toEmail, String subject, String body, String replyToEmail) {
        return sendEmail(toEmail, subject, body, EmailLayout.fromText(body), replyToEmail);
    }

    public boolean sendEmail(String toEmail, String subject, String text, String html, String replyToEmail) {
        Map<String, Object> payload = buildPayload(toEmail, subject, text, html, replyToEmail);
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

    Map<String, Object> buildPayload(String toEmail, String subject, String text, String html, String replyToEmail) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("from", fromEmail);
        payload.put("to", List.of(toEmail));
        payload.put("subject", subject);
        payload.put("text", text);
        if (html != null) {
            payload.put("html", html);
        }
        if (replyToEmail != null) {
            payload.put("reply_to", replyToEmail);
        }
        return payload;
    }

    // Local part carries the product id back through Resend's Inbound webhook.
    public String buildReplyToAddress(Long productId) {
        return "product-" + productId + "@" + inboundEmailDomain;
    }

    /**
     * Outreach email. Each flagged ingredient gets the exact question the scholar ruling needs
     * answered (see docs/decisions.md), numbered so the reply can follow along.
     */
    public String buildManufacturerEmail(String productName, String company, List<String> flaggedIngredients) {
        StringBuilder questions = new StringBuilder();
        int number = 1;
        if (flaggedIngredients != null) {
            for (String ingredient : flaggedIngredients) {
                questions.append(number++).append(". ").append(ingredientQuestion(ingredient)).append("\n\n");
            }
        }
        if (number == 1) {
            questions.append(number++).append(". Do any ingredients in this product come from animal sources")
                    .append(" or contain alcohol? If so, which ones and from what source?\n\n");
        }
        questions.append(number).append(". Is this product certified halal? If so, by which organization")
                .append(" (for example HMS, HFSAA, HMC or HMA)?\n\n");

        String greeting = (company != null && !company.isEmpty()) ? "Dear " + company + " team" : "Hello";

        return greeting + ",\n\n"
                + "We're reaching out on behalf of Luqmah, a service that helps Muslim consumers verify the halal status of food products.\n\n"
                + "We're currently reviewing " + productName + " and would appreciate answers to the following questions:\n\n"
                + questions
                + "Thank you for your time and transparency.\n\n"
                + "Best regards,\n"
                + "The Luqmah Team";
    }

    private static String ingredientQuestion(String ingredient) {
        String name = ingredient.toLowerCase();
        if (name.contains("gelatin")) {
            return ingredient + ": Is it made from fish, beef (bovine), pork (porcine), or another source?"
                    + " If it comes from an animal other than fish, is it halal-certified?";
        }
        if (name.contains("natural flavor")) {
            return ingredient + ": Can you confirm the flavors are not derived from wine or date-derived alcohol,"
                    + " and contain no animal-derived sources except dairy?";
        }
        return ingredient + ": Is it derived from plant, animal, synthetic or microbial sources?"
                + " If animal, which animal, and is it halal-certified? Is any alcohol used in making it?";
    }
}