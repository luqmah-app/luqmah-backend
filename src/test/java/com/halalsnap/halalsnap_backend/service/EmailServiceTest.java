package com.halalsnap.halalsnap_backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailServiceTest {

    private final EmailService emailService = new EmailService();

    @Test
    void outreachEmail_asksTheQuestionsTheRulingNeeds() {
        String body = emailService.buildManufacturerEmail(
                "Gummy Bears", "Candy Co", List.of("Gelatin", "Natural Flavors", "Mono- and Diglycerides"));

        assertTrue(body.contains("1. Gelatin: Is it made from fish, beef (bovine), pork (porcine)"));
        assertTrue(body.contains("2. Natural Flavors: Can you confirm the flavors are not derived from wine or date-derived alcohol"));
        assertTrue(body.contains("contain no animal-derived sources except dairy"));
        assertTrue(body.contains("3. Mono- and Diglycerides: Is it derived from plant, animal, synthetic or microbial sources?"));
        assertTrue(body.contains("4. Is this product certified halal? If so, by which organization"));
    }

    @Test
    void outreachEmail_noFlaggedIngredients_stillAsksSomethingUseful() {
        String body = emailService.buildManufacturerEmail("Gummy Bears", null, List.of());

        assertTrue(body.startsWith("Hello,\n"), "no company name: no \"Dear team team\"");
        assertTrue(body.contains("1. Do any ingredients in this product come from animal sources"));
        assertTrue(body.contains("2. Is this product certified halal?"));
    }
}
