package com.halalsnap.halalsnap_backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Score breakdown used below: role words (capped at 40), market (+25 only with a role word or
 * support department / -50), domain vs company
 * (+15 / -30), .org (-30), verification (valid +10, accept_all +3), confidence / 10.
 * Emails at 50 or more are saved (OUTREACH_MIN_SCORE).
 */
class EmailScorerTest {

    private static final int CUTOFF = 50;

    private static int score(String address, String company) {
        return score(address, company, "valid", 90);
    }

    private static int score(String address, String company, String status, int confidence) {
        return score(address, company, status, confidence, null);
    }

    private static int score(String address, String company, String status, int confidence, String department) {
        HunterService.HunterEmail email = new HunterService.HunterEmail(
                address, "generic", confidence, department, new HunterService.Verification(status));
        return EmailScorer.score(email, "US", company);
    }

    // ---- 1. domain must belong to the company ----

    @Test
    void wrongCompanyDomain_fallsBelowCutoff() {
        // the Conagra -> congobrands.com case: 40 + 10 + 9 - 30
        assertEquals(29, score("customer.service@congobrands.com", "Conagra"));
    }

    @Test
    void matchingCompanyDomain_getsBonus() {
        // 40 + 10 + 9 + 15
        assertEquals(74, score("customer.service@conagrabrands.com", "Conagra"));
    }

    @Test
    void companyWithApostrophe_matchesDomain() {
        // "Hershey's" matches thehersheycompany.com: 30 + 10 + 9 + 15
        assertEquals(64, score("consumer@thehersheycompany.com", "Hershey's"));
    }

    @Test
    void genericCompanyWordsAreIgnored() {
        // "Brands" alone must not match congobrands.com
        assertEquals(29, score("customer.service@congobrands.com", "Conagra Brands"));
    }

    @Test
    void parentCompanyDomainFromBrandSearch_isPenalized() {
        // decided trade-off: a correct parent email from a brand search drops below the cutoff
        assertTrue(score("consumer.affairs@mondelezinternational.com", "Oreo") < CUTOFF);
    }

    @Test
    void noCompanyName_noDomainAdjustment() {
        // 20 + 10 + 9
        assertEquals(39, score("info@brand.com", null));
    }

    // ---- 2. .org penalty ----

    @Test
    void orgDomain_isPenalized() {
        // 20 + 10 + 9 + 15 - 30
        assertEquals(24, score("info@conagrafoundation.org", "Conagra"));
    }

    // ---- 3. "affairs" keyword ----

    @Test
    void consumerAffairs_beatsInfo_evenWithWeakerVerification() {
        // consumer + affairs capped at 40, + 3 + 5 + 15
        int affairs = score("consumer.affairs@generalmills.com", "General Mills", "accept_all", 50);
        // 20 + 10 + 9 + 15
        int info = score("info@generalmills.com", "General Mills");
        assertEquals(63, affairs);
        assertEquals(54, info);
    }

    // ---- 4. foreign offices ----

    @Test
    void countryJoinedToRoleWord_isForeign() {
        // 20 - 50 + 10 + 9 + 15
        assertEquals(4, score("infouk@kraftheinzcompany.com", "Kraft Heinz"));
    }

    @Test
    void countryInSubdomain_isForeign() {
        assertEquals(4, score("info@uk.kraftheinzcompany.com", "Kraft Heinz"));
    }

    @Test
    void countryCodeTld_stillForeign() {
        // brand.co.uk: company label is "nestle", market UK
        assertEquals(4, score("info@nestle.co.uk", "Nestle"));
    }

    // ---- cases from a real Hunter run (2026-11-05) ----

    @Test
    void unmappedCountryDomain_isForeign() {
        // Hunter resolved Conagra to its Peru site: 20 + 15 support + 10 + 9 + 15 - 50
        assertEquals(19, score("informes@conagra.com.pe", "Conagra", "valid", 99, "support"));
    }

    @Test
    void genericTwoLetterDomain_isNotForeign() {
        assertEquals(54, score("contactus@tyson.io", "Tyson"));
    }

    @Test
    void usMarkerWithoutRoleWord_getsNoBonus() {
        // import desk is disqualified outright
        assertEquals(EmailScorer.DISQUALIFIED, score("import_usa@mccormick.com", "McCormick"));
        // a non-role inbox with "usa" doesn't get the market bonus: 10 + 9 + 15
        assertEquals(34, score("kitchens_usa@mccormick.com", "McCormick"));
    }

    @Test
    void foreignConsumerInboxes_fallBelowCutoff() {
        assertTrue(score("au_customerfeedback@mccormick.com", "McCormick", "valid", 95, "support") < CUTOFF);
        assertTrue(score("contactpet-za@mars.com", "Mars", null, 95, "support") < CUTOFF);
        assertTrue(score("info.bulgaria@ferrero.com", "Ferrero", "accept_all", 81, "support") < CUTOFF);
        assertTrue(score("info.fi@haribo.com", "Haribo", "valid", 95, "support") < CUTOFF);
    }

    @Test
    void usConsumerInbox_stillWins() {
        // 20 + 15 support + 25 US + 10 + 9 + 15
        assertEquals(94, score("info-us@haribo.com", "Haribo", "valid", 95, "support"));
    }

    @Test
    void contactUs_isNotReadAsUnitedStates() {
        // 20 + 10 + 9 + 15, no market bonus or penalty
        assertEquals(54, score("contactus@kraftheinzcompany.com", "Kraft Heinz"));
    }

    // ---- 5. foodservice and PR ----

    @Test
    void foodserviceAndPublicRelations_areDisqualified() {
        assertEquals(EmailScorer.DISQUALIFIED, score("foodservice@kraftheinzcompany.com", "Kraft Heinz"));
        assertEquals(EmailScorer.DISQUALIFIED, score("food.service@kraftheinzcompany.com", "Kraft Heinz"));
        assertEquals(EmailScorer.DISQUALIFIED, score("publicrelations@kraftheinzcompany.com", "Kraft Heinz"));
        assertEquals(EmailScorer.DISQUALIFIED, score("public.relations@kraftheinzcompany.com", "Kraft Heinz"));
    }
}
