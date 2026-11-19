package com.halalsnap.halalsnap_backend;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.DeviceToken;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.ReviewStatus;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.model.VerdictHistory;
import com.halalsnap.halalsnap_backend.model.Waitlist;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.DeviceTokenRepository;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.ScanHistoryRepository;
import com.halalsnap.halalsnap_backend.repository.VerdictHistoryRepository;
import com.halalsnap.halalsnap_backend.repository.WaitlistRepository;
import com.halalsnap.halalsnap_backend.scheduler.ProductScheduler;
import com.halalsnap.halalsnap_backend.security.RateLimitFilter;
import com.halalsnap.halalsnap_backend.service.EmailService;
import com.halalsnap.halalsnap_backend.service.IngredientRuleService;
import com.halalsnap.halalsnap_backend.service.JwtService;
import com.halalsnap.halalsnap_backend.service.SupabaseAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
@ActiveProfiles("test")
class IntegrationTests {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private WaitlistRepository waitlistRepository;

    @Autowired
    private ManufacturerEmailRepository manufacturerEmailRepository;

    @Autowired
    private VerdictHistoryRepository verdictHistoryRepository;

    @Autowired
    private ProductScheduler productScheduler;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private ScanHistoryRepository scanHistoryRepository;

    @Autowired
    private IngredientRuleService ingredientRuleService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private SupabaseAdminService supabaseAdminService;

    private MockMvc mockMvc;

    private static final String TOKEN = "Bearer test-token";
    private static final String USER_EMAIL = "tester@example.com";

    @BeforeEach
    void setUp() {
        mockMvc = webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        // every test request comes from one IP; reset the 30/min limit so the suite doesn't hit 429
        ((Map<?, ?>) ReflectionTestUtils.getField(rateLimitFilter, "rateBuckets")).clear();

        // delete children before parents to respect foreign keys
        manufacturerEmailRepository.deleteAll();
        verdictHistoryRepository.deleteAll();
        waitlistRepository.deleteAll();
        scanHistoryRepository.deleteAll();
        productRepository.deleteAll();
        deviceTokenRepository.deleteAll();
        appUserRepository.deleteAll();

        AppUser user = new AppUser();
        user.setEmail(USER_EMAIL);
        user.setPassword("supabase-managed");
        user.setRole(UserRole.USER);
        appUserRepository.save(user);

        when(jwtService.extractUsername("test-token")).thenReturn(USER_EMAIL);
        when(jwtService.isEmailVerified("test-token")).thenReturn(true);
        when(jwtService.extractSubject("test-token")).thenReturn("uid-tester");
        when(supabaseAdminService.isConfigured()).thenReturn(true);
    }

    private Product saveProduct(String barcode, ProductStatus status) {
        Product p = new Product();
        p.setBarcode(barcode);
        p.setName("Test Product " + barcode);
        p.setCompany("Test Co");
        p.setIngredients("sugar, water");
        p.setStatus(status);
        p.setExpiresAt(LocalDateTime.now().plusMonths(2));
        return productRepository.save(p);
    }

    // ---- Public endpoints ----

    @Test
    void getProductById_returnsProduct() throws Exception {
        Product p = saveProduct("111", ProductStatus.HALAL);

        mockMvc.perform(get("/api/products/" + p.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.barcode").value("111"))
                .andExpect(jsonPath("$.status").value("HALAL"));
    }

    @Test
    void getProductById_missing_returns404() throws Exception {
        mockMvc.perform(get("/api/products/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Product not found"));
    }

    @Test
    void search_returnsPaginatedResults() throws Exception {
        saveProduct("222", ProductStatus.DOUBTFUL);

        mockMvc.perform(get("/api/products/search?query=Test&page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").exists());
    }

    @Test
    void verdictHistory_isPublic_returnsArray() throws Exception {
        Product p = saveProduct("333", ProductStatus.DOUBTFUL);

        mockMvc.perform(get("/api/verdict/history/" + p.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void verdictHistory_missingProduct_returns404() throws Exception {
        mockMvc.perform(get("/api/verdict/history/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Product not found"));
    }

    // ---- Auth-protected endpoints ----

    @Test
    void authMe_withoutToken_returns403() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authMe_withToken_returnsUser() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(USER_EMAIL))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void history_withToken_returnsPaginated() throws Exception {
        mockMvc.perform(get("/api/products/history").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    // ---- Waitlist (verified email requirement) ----

    @Test
    void joinWaitlist_verifiedUser_doubtfulProduct_succeeds() throws Exception {
        Product p = saveProduct("444", ProductStatus.DOUBTFUL);

        mockMvc.perform(post("/api/waitlist/join/" + p.getId()).header("Authorization", TOKEN))
                .andExpect(status().isOk());
    }

    @Test
    void joinWaitlist_unverifiedUser_returns400() throws Exception {
        when(jwtService.isEmailVerified("test-token")).thenReturn(false);
        Product p = saveProduct("555", ProductStatus.DOUBTFUL);

        mockMvc.perform(post("/api/waitlist/join/" + p.getId()).header("Authorization", TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Please verify your email before joining the waitlist"));
    }

    @Test
    void joinWaitlist_nonDoubtfulProduct_returns400() throws Exception {
        Product p = saveProduct("666", ProductStatus.HALAL);

        mockMvc.perform(post("/api/waitlist/join/" + p.getId()).header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
    }

    // ---- Admin outreach queues ----

    private void setRole(UserRole role) {
        AppUser user = appUserRepository.findByEmail(USER_EMAIL).orElseThrow();
        user.setRole(role);
        appUserRepository.save(user);
    }

    private Product saveProduct(String barcode, ProductStatus status, String company, String manufacturerEmail) {
        Product p = saveProduct(barcode, status);
        p.setCompany(company);
        p.setManufacturerEmail(manufacturerEmail);
        return productRepository.save(p);
    }

    @Test
    void missingContact_groupsDoubtfulProductsWithoutEmailByCompany() throws Exception {
        setRole(UserRole.ADMIN);
        saveProduct("701", ProductStatus.DOUBTFUL, "Big Co", null);
        saveProduct("702", ProductStatus.DOUBTFUL, "Big Co", null);
        saveProduct("703", ProductStatus.DOUBTFUL, "Small Co", null);
        saveProduct("704", ProductStatus.DOUBTFUL, null, null);
        saveProduct("705", ProductStatus.DOUBTFUL, "Has Email Co", "info@hasemail.com");
        saveProduct("706", ProductStatus.HALAL, "Halal Co", null);

        mockMvc.perform(get("/api/admin/outreach/missing-contact").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].company").value("Big Co"))
                .andExpect(jsonPath("$[0].productCount").value(2))
                .andExpect(jsonPath("$[0].products.length()").value(2))
                .andExpect(jsonPath("$[1].company").value("Small Co"))
                .andExpect(jsonPath("$[2].company").value("Unknown"))
                .andExpect(jsonPath("$[2].products[0].barcode").value("704"));
    }

    @Test
    void scholar_canReadPendingAndMissingContactLists() throws Exception {
        setRole(UserRole.SCHOLAR);
        saveProduct("801", ProductStatus.DOUBTFUL, "Pending Co", "info@pending.com");
        saveProduct("802", ProductStatus.DOUBTFUL, "Missing Co", null);

        mockMvc.perform(get("/api/admin/outreach/pending").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].barcode").value("801"));

        mockMvc.perform(get("/api/admin/outreach/missing-contact").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].company").value("Missing Co"));
    }

    @Test
    void scholar_cannotUseOtherAdminEndpoints() throws Exception {
        setRole(UserRole.SCHOLAR);

        mockMvc.perform(get("/api/admin/company-contacts").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/outreach/no-reply").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());
    }

    @Test
    void regularUser_cannotReadMissingContactList() throws Exception {
        mockMvc.perform(get("/api/admin/outreach/missing-contact").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());
    }

    // ---- Manufacturer reply review ----

    private ManufacturerEmail saveReply(Product product, ProductStatus suggested, ReviewStatus reviewStatus) {
        ManufacturerEmail reply = new ManufacturerEmail();
        reply.setProduct(product);
        reply.setEmailType(EmailType.INCOMING);
        reply.setSubject("Re: Halal Status Inquiry");
        reply.setBody("Our gelatin is plant-based.");
        reply.setReceivedAt(LocalDateTime.now());
        reply.setSuggestedStatus(suggested);
        reply.setSuggestedReason(suggested == null ? null : "Manufacturer confirmed plant-based gelatin");
        reply.setReviewStatus(reviewStatus);
        return manufacturerEmailRepository.save(reply);
    }

    @Test
    void pendingReplies_listsOnlyUnreviewedReplies() throws Exception {
        setRole(UserRole.SCHOLAR);
        Product p = saveProduct("901", ProductStatus.DOUBTFUL);
        ManufacturerEmail pending = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);
        saveReply(p, ProductStatus.HALAL, ReviewStatus.APPROVED);

        mockMvc.perform(get("/api/admin/replies/pending").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].replyId").value(pending.getId()))
                .andExpect(jsonPath("$[0].currentStatus").value("DOUBTFUL"))
                .andExpect(jsonPath("$[0].suggestedStatus").value("HALAL"));
    }

    @Test
    void approveReply_withoutStatus_appliesAiSuggestion() throws Exception {
        setRole(UserRole.SCHOLAR);
        Product p = saveProduct("902", ProductStatus.DOUBTFUL);
        p.setReVerifying(true);
        productRepository.save(p);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HALAL"));

        Product updated = productRepository.findById(p.getId()).orElseThrow();
        assertEquals(ProductStatus.HALAL, updated.getStatus());
        assertEquals("Manufacturer confirmed plant-based gelatin", updated.getVerdictReason());
        assertFalse(updated.isReVerifying());

        ManufacturerEmail reviewed = manufacturerEmailRepository.findById(reply.getId()).orElseThrow();
        assertEquals(ReviewStatus.APPROVED, reviewed.getReviewStatus());
        assertEquals(USER_EMAIL, reviewed.getReviewedBy());

        List<VerdictHistory> history = verdictHistoryRepository.findByProductOrderByChangedAtDesc(updated);
        assertEquals(1, history.size());
        assertEquals(USER_EMAIL, history.get(0).getChangedBy().getEmail());

        // The public history endpoint must not reveal who made the change.
        mockMvc.perform(get("/api/verdict/history/" + updated.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].newStatus").value("HALAL"))
                .andExpect(jsonPath("$[0].changedBy").doesNotExist());
    }

    @Test
    void approveReply_reviewerCanSetDifferentVerdict() throws Exception {
        setRole(UserRole.ADMIN);
        Product p = saveProduct("903", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve")
                        .param("status", "HARAM")
                        .param("reason", "Gelatin is from pork")
                        .header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HARAM"));

        Product updated = productRepository.findById(p.getId()).orElseThrow();
        assertEquals(ProductStatus.HARAM, updated.getStatus());
        assertEquals("Gelatin is from pork", updated.getVerdictReason());
    }

    @Test
    void approveReply_noSuggestionAndNoStatus_returns400() throws Exception {
        setRole(UserRole.ADMIN);
        Product p = saveProduct("904", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, null, ReviewStatus.PENDING);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());

        assertEquals(ProductStatus.DOUBTFUL, productRepository.findById(p.getId()).orElseThrow().getStatus());
    }

    @Test
    void approveReply_alreadyReviewed_returns400() throws Exception {
        setRole(UserRole.ADMIN);
        Product p = saveProduct("905", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.REJECTED);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectReply_leavesProductUnchanged() throws Exception {
        setRole(UserRole.SCHOLAR);
        Product p = saveProduct("906", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/reject").header("Authorization", TOKEN))
                .andExpect(status().isOk());

        assertEquals(ProductStatus.DOUBTFUL, productRepository.findById(p.getId()).orElseThrow().getStatus());
        assertEquals(ReviewStatus.REJECTED,
                manufacturerEmailRepository.findById(reply.getId()).orElseThrow().getReviewStatus());
    }

    // ---- Ingredient rules (seeded from mashbuh_seed.json) ----

    @Test
    void creamOfTartar_isHaram_butTartaricAcidIsNotFlagged() {
        // the seeder runs after the service first loads, so reload from the seeded table
        ingredientRuleService.loadRules();

        IngredientRuleService.VerdictResult creamOfTartar = ingredientRuleService.evaluate("sugar, cream of tartar, salt");
        assertEquals(ProductStatus.HARAM, creamOfTartar.status());
        assertEquals(List.of("Cream of Tartar"), creamOfTartar.flaggedIngredients());

        assertEquals(ProductStatus.HARAM, ingredientRuleService.evaluate("potassium bitartrate").status());
        assertEquals(ProductStatus.HALAL, ingredientRuleService.evaluate("sugar, tartaric acid").status());
    }

    @Test
    void sakibRulings_clearedIngredientsDontFlagAndHideBroadRules() {
        ingredientRuleService.loadRules();

        // cleared specific rule still hides the broad rule in the same item
        assertHalalUnflagged("sugar, soy lecithin (emulsifier)");
        assertHalalUnflagged("vanilla flavor");
        assertHalalUnflagged("yeast, flour");
        assertHalalUnflagged("bone char");

        // confirmed microbial/vegetable enzymes are cleared, unconfirmed ones are not
        assertHalalUnflagged("microbial rennet");
        assertHalalUnflagged("rennet (microbial)");
        assertHalalUnflagged("animal-free microbial rennet");
        assertHalalUnflagged("enzymes (microbial)");
        assertEquals(ProductStatus.DOUBTFUL, ingredientRuleService.evaluate("rennet").status());
        assertEquals(ProductStatus.DOUBTFUL, ingredientRuleService.evaluate("enzymes").status());
        assertEquals(ProductStatus.DOUBTFUL, ingredientRuleService.evaluate("emulsifier").status());

        // "natural" keeps the Natural Flavors rule, so this stays doubtful
        assertEquals(ProductStatus.DOUBTFUL, ingredientRuleService.evaluate("natural vanilla flavor").status());
    }

    @Test
    void shellfish_isHalalWithHanafiDisclaimer() {
        ingredientRuleService.loadRules();

        IngredientRuleService.VerdictResult shrimp = ingredientRuleService.evaluate("shrimp, salt");
        assertEquals(ProductStatus.HALAL, shrimp.status());
        assertTrue(shrimp.flaggedIngredients().isEmpty());
        assertEquals(1, shrimp.disclaimers().size());
        assertTrue(shrimp.disclaimers().get(0).contains("Hanafi"));

        // the disclaimer rides along with other verdicts too
        IngredientRuleService.VerdictResult mixed = ingredientRuleService.evaluate("crab, gelatin");
        assertEquals(ProductStatus.DOUBTFUL, mixed.status());
        assertEquals(List.of("Gelatin"), mixed.flaggedIngredients());
        assertEquals(1, mixed.disclaimers().size());

        assertTrue(ingredientRuleService.evaluate("sugar, salt").disclaimers().isEmpty());

        // imitation crab is fish: no Hanafi note, even with its own ingredients in brackets
        assertTrue(ingredientRuleService.evaluate("imitation crab").disclaimers().isEmpty());
        assertTrue(ingredientRuleService.evaluate("rice, imitation crab (pollock, starch), nori").disclaimers().isEmpty());
        assertTrue(ingredientRuleService.evaluate("crab sticks").disclaimers().isEmpty());
        // real crab elsewhere in the list still gets the note
        assertEquals(1, ingredientRuleService.evaluate("imitation crab, crab extract").disclaimers().size());
    }

    @Test
    void shellacAndVanilla_carryDisclaimers() {
        ingredientRuleService.loadRules();

        IngredientRuleService.VerdictResult shellac = ingredientRuleService.evaluate("sugar, shellac");
        assertEquals(ProductStatus.DOUBTFUL, shellac.status());
        assertTrue(shellac.disclaimers().get(0).contains("shellac"));

        IngredientRuleService.VerdictResult vanilla = ingredientRuleService.evaluate("sugar, vanilla extract");
        assertEquals(ProductStatus.HALAL, vanilla.status());
        assertTrue(vanilla.disclaimers().get(0).contains("trace alcohol"));

        // the alcohol note is on vanilla extract only, not plain vanilla flavor
        assertTrue(ingredientRuleService.evaluate("vanilla flavor").disclaimers().isEmpty());

        IngredientRuleService.VerdictResult flavors = ingredientRuleService.evaluate("sugar, natural flavors");
        assertEquals(ProductStatus.DOUBTFUL, flavors.status());
        assertTrue(flavors.disclaimers().get(0).contains("trace amounts of alcohol"));
    }

    private void assertHalalUnflagged(String ingredients) {
        IngredientRuleService.VerdictResult result = ingredientRuleService.evaluate(ingredients);
        assertEquals(ProductStatus.HALAL, result.status(), ingredients);
        assertTrue(result.flaggedIngredients().isEmpty(), ingredients + " flagged " + result.flaggedIngredients());
    }

    // ---- Endpoints not covered elsewhere ----

    @Test
    void health_isPublic() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void history_withoutToken_returns403() throws Exception {
        mockMvc.perform(get("/api/products/history"))
                .andExpect(status().isForbidden());
    }

    @Test
    void scan_existingProduct_guestNeedsDeviceId() throws Exception {
        saveProduct("971", ProductStatus.HALAL);

        mockMvc.perform(get("/api/products/scan/971"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/products/scan/971").header("X-Device-Id", "device-971"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.barcode").value("971"));
    }

    @Test
    void scan_fakeAuthorizationHeader_stillCountsAsGuest() throws Exception {
        saveProduct("979", ProductStatus.HALAL);

        // junk token isn't valid, so no device id = rejected like any guest
        mockMvc.perform(get("/api/products/scan/979").header("Authorization", "Bearer junk"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sync_badToken_returns401() throws Exception {
        when(jwtService.extractUsername("bad-token"))
                .thenThrow(new org.springframework.security.authentication.BadCredentialsException("expired"));

        mockMvc.perform(post("/api/auth/sync").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid or expired token"));
    }

    @Test
    void apiDocs_offByDefault() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
    }

    @Test
    void scan_signedIn_addsToHistory() throws Exception {
        saveProduct("972", ProductStatus.HALAL);

        mockMvc.perform(get("/api/products/scan/972").header("Authorization", TOKEN))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/products/history").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].barcode").value("972"));
    }

    @Test
    void sync_newUser_createsAccountAsUser() throws Exception {
        when(jwtService.extractUsername("new-token")).thenReturn("new@example.com");

        mockMvc.perform(post("/api/auth/sync").header("Authorization", "Bearer new-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.role").value("USER"));
        assertTrue(appUserRepository.findByEmail("new@example.com").isPresent());
    }

    @Test
    void verdictOverride_scholarChangesVerdict_userCannot() throws Exception {
        Product p = saveProduct("973", ProductStatus.DOUBTFUL);

        mockMvc.perform(post("/api/verdict/override/" + p.getId()).param("newStatus", "HALAL")
                        .header("Authorization", TOKEN))
                .andExpect(status().isForbidden());

        setRole(UserRole.SCHOLAR);
        mockMvc.perform(post("/api/verdict/override/" + p.getId()).param("newStatus", "HALAL")
                        .param("reason", "Gelatin confirmed bovine, zabiha certified")
                        .header("Authorization", TOKEN))
                .andExpect(status().isOk());

        Product after = productRepository.findById(p.getId()).orElseThrow();
        assertEquals(ProductStatus.HALAL, after.getStatus());
        assertEquals("Gelatin confirmed bovine, zabiha certified", after.getVerdictReason());
        assertEquals(1, verdictHistoryRepository.findByProductOrderByChangedAtDesc(after).size());
    }

    @Test
    void verdictOverride_sameVerdict_keepsWaitlistAndNoHistory() throws Exception {
        setRole(UserRole.SCHOLAR);
        Product p = saveProduct("978", ProductStatus.DOUBTFUL);
        p.setReVerifying(true);
        productRepository.save(p);
        Waitlist entry = new Waitlist();
        entry.setProduct(p);
        entry.setUser(appUserRepository.findByEmail(USER_EMAIL).orElseThrow());
        waitlistRepository.save(entry);

        mockMvc.perform(post("/api/verdict/override/" + p.getId()).param("newStatus", "DOUBTFUL")
                        .header("Authorization", TOKEN))
                .andExpect(status().isOk());

        Product after = productRepository.findById(p.getId()).orElseThrow();
        assertFalse(after.isReVerifying());
        assertEquals(1, waitlistRepository.findAllByProduct(after).size());
        assertTrue(verdictHistoryRepository.findByProductOrderByChangedAtDesc(after).isEmpty());
        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void setManufacturerEmail_canSaveAsCompanyContact() throws Exception {
        setRole(UserRole.ADMIN);
        Product p = saveProduct("974", ProductStatus.DOUBTFUL, "Contact Co", null);

        mockMvc.perform(patch("/api/products/" + p.getId() + "/manufacturer-email")
                        .param("email", "consumer@contactco.com").param("saveForCompany", "Contact Co")
                        .header("Authorization", TOKEN))
                .andExpect(status().isOk());

        assertEquals("consumer@contactco.com",
                productRepository.findById(p.getId()).orElseThrow().getManufacturerEmail());
        mockMvc.perform(get("/api/admin/company-contacts").header("Authorization", TOKEN))
                .andExpect(jsonPath("$[?(@.companyName == 'contact co')].source").value("MANUAL"));
    }

    @Test
    void sendManufacturerEmail_validatesAndRecords() throws Exception {
        setRole(UserRole.ADMIN);
        Product noEmail = saveProduct("975", ProductStatus.DOUBTFUL);
        Product halal = saveProduct("976", ProductStatus.HALAL, "Halal Co", "info@halalco.com");
        Product ready = saveProduct("977", ProductStatus.DOUBTFUL, "Ready Co", "info@readyco.com");
        when(emailService.sendEmail(eq("info@readyco.com"), anyString(), any(), any())).thenReturn(true);

        mockMvc.perform(post("/api/products/" + noEmail.getId() + "/send-manufacturer-email").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/products/" + halal.getId() + "/send-manufacturer-email").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/products/" + ready.getId() + "/send-manufacturer-email").header("Authorization", TOKEN))
                .andExpect(status().isOk());
        assertTrue(manufacturerEmailRepository.existsByProductAndEmailType(ready, EmailType.OUTGOING));

        // second send needs resend=true
        mockMvc.perform(post("/api/products/" + ready.getId() + "/send-manufacturer-email").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        // resend is blocked for 7 days after the last email
        mockMvc.perform(post("/api/products/" + ready.getId() + "/send-manufacturer-email").param("resend", "true")
                        .header("Authorization", TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("You can resend from")));

        ManufacturerEmail sent = manufacturerEmailRepository.findByProductAndEmailType(ready, EmailType.OUTGOING).get(0);
        sent.setSentAt(LocalDateTime.now().minusDays(8));
        manufacturerEmailRepository.save(sent);

        mockMvc.perform(post("/api/products/" + ready.getId() + "/send-manufacturer-email").param("resend", "true")
                        .header("Authorization", TOKEN))
                .andExpect(status().isOk());
        assertEquals(1, manufacturerEmailRepository.findByProductAndEmailType(ready, EmailType.OUTGOING).size());
    }

    @Test
    void reviewReply_secondDecisionIsRejected() throws Exception {
        setRole(UserRole.SCHOLAR);
        Product p = saveProduct("995", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/reject").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());

        assertEquals(ReviewStatus.APPROVED,
                manufacturerEmailRepository.findById(reply.getId()).orElseThrow().getReviewStatus());
        assertEquals(1, verdictHistoryRepository.findByProductOrderByChangedAtDesc(p).size());
    }

    @Test
    void reviewReply_rejectThenApproveIsRejected() throws Exception {
        setRole(UserRole.SCHOLAR);
        Product p = saveProduct("996", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/reject").header("Authorization", TOKEN))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());

        assertEquals(ProductStatus.DOUBTFUL, productRepository.findById(p.getId()).orElseThrow().getStatus());
    }

    @Test
    void updateRole_adminOnly() throws Exception {
        addOtherUser();

        setRole(UserRole.SCHOLAR);
        mockMvc.perform(patch("/api/admin/users/" + OTHER_EMAIL + "/role").param("role", "SCHOLAR")
                        .header("Authorization", TOKEN))
                .andExpect(status().isForbidden());

        setRole(UserRole.ADMIN);
        mockMvc.perform(patch("/api/admin/users/" + OTHER_EMAIL + "/role").param("role", "SCHOLAR")
                        .header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SCHOLAR"));
        assertEquals(UserRole.SCHOLAR, appUserRepository.findByEmail(OTHER_EMAIL).orElseThrow().getRole());
    }

    @Test
    void putCompanyContact_validatesAndSavesManual() throws Exception {
        setRole(UserRole.ADMIN);

        mockMvc.perform(put("/api/admin/company-contacts").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"companyName\":\"Put Co\",\"email\":\"nope\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/company-contacts").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"companyName\":\"Put Co\",\"email\":\"consumer@putco.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.email").value("consumer@putco.com"));
    }

    @Test
    void inboundWebhook_badSignatureRejected_otherEventsIgnored() throws Exception {
        String body = "{\"type\":\"email.sent\",\"data\":{\"email_id\":\"x\"}}";
        String ts = String.valueOf(System.currentTimeMillis() / 1000);

        mockMvc.perform(post("/api/emails/inbound").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("svix-id", "msg_1").header("svix-timestamp", ts)
                        .header("svix-signature", "v1,bm90LXZhbGlk"))
                .andExpect(status().isUnauthorized());

        // test profile secret is whsec_dGVzdA== ("test")
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec("test".getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = java.util.Base64.getEncoder().encodeToString(
                mac.doFinal(("msg_1." + ts + "." + body).getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        mockMvc.perform(post("/api/emails/inbound").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("svix-id", "msg_1").header("svix-timestamp", ts)
                        .header("svix-signature", "v1," + sig))
                .andExpect(status().isOk())
                .andExpect(content().string("Event ignored (not email.received)"));
    }

    // ---- Push device tokens ----

    private static final String OTHER_TOKEN = "Bearer other-token";
    private static final String OTHER_EMAIL = "other@example.com";

    private void addOtherUser() {
        AppUser other = new AppUser();
        other.setEmail(OTHER_EMAIL);
        other.setPassword("supabase-managed");
        other.setRole(UserRole.USER);
        appUserRepository.save(other);
        when(jwtService.extractUsername("other-token")).thenReturn(OTHER_EMAIL);
    }

    private String fidOwner(String fid) {
        return deviceTokenRepository.findByFid(fid).map(t -> t.getUser().getEmail()).orElse(null);
    }

    @Test
    void registerFid_savesAndMovesToNewAccount() throws Exception {
        addOtherUser();

        mockMvc.perform(post("/api/notifications/register").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-1\"}"))
                .andExpect(status().isOk());
        assertEquals(USER_EMAIL, fidOwner("fcm-1"));

        // same phone, different account logs in
        mockMvc.perform(post("/api/notifications/register").header("Authorization", OTHER_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-1\"}"))
                .andExpect(status().isOk());
        assertEquals(OTHER_EMAIL, fidOwner("fcm-1"));
        assertEquals(1, deviceTokenRepository.count());
    }

    @Test
    void registerFid_blank_returns400() throws Exception {
        mockMvc.perform(post("/api/notifications/register").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registerFid_withoutLogin_isRejected() throws Exception {
        mockMvc.perform(post("/api/notifications/register")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-1\"}"))
                .andExpect(status().is4xxClientError());
        assertEquals(0, deviceTokenRepository.count());
    }

    @Test
    void unregisterFid_removesOnlyCallersOwnFid() throws Exception {
        addOtherUser();
        mockMvc.perform(post("/api/notifications/register").header("Authorization", TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-mine\"}"));

        // another account can't remove it
        mockMvc.perform(post("/api/notifications/unregister").header("Authorization", OTHER_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-mine\"}"))
                .andExpect(status().isOk());
        assertEquals(USER_EMAIL, fidOwner("fcm-mine"));

        // the owner can, and calling again is fine
        mockMvc.perform(post("/api/notifications/unregister").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-mine\"}"))
                .andExpect(status().isOk());
        assertNull(fidOwner("fcm-mine"));
        mockMvc.perform(post("/api/notifications/unregister").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fid\":\"fcm-mine\"}"))
                .andExpect(status().isOk());
    }

    // ---- Nightly re-check ----

    @Test
    void nightlyRecheck_verdictFlip_notifiesWaitlistAndLogsHistory() {
        ingredientRuleService.loadRules();
        Product bread = saveProduct("961", ProductStatus.DOUBTFUL);
        bread.setIngredients("flour, yeast, salt"); // yeast is cleared now
        bread.setExpiresAt(LocalDateTime.now().minusDays(1));
        productRepository.save(bread);

        Waitlist entry = new Waitlist();
        entry.setProduct(bread);
        entry.setUser(appUserRepository.findByEmail(USER_EMAIL).orElseThrow());
        waitlistRepository.save(entry);

        productScheduler.checkExpiredProducts();

        Product after = productRepository.findById(bread.getId()).orElseThrow();
        assertEquals(ProductStatus.HALAL, after.getStatus());
        verify(emailService).sendEmail(eq(USER_EMAIL), contains("Test Product 961"), contains("HALAL"),
                contains(">Halal<"), any());
        assertTrue(waitlistRepository.findAllByProduct(after).isEmpty());
        List<VerdictHistory> history = verdictHistoryRepository.findByProductOrderByChangedAtDesc(after);
        assertEquals(1, history.size());
        assertEquals(ProductStatus.DOUBTFUL, history.get(0).getPreviousStatus());
    }

    @Test
    void nightlyRecheck_stillDoubtful_refreshesFlaggedList() {
        ingredientRuleService.loadRules();
        // the Nutella case: lecithin and vanillin were doubtful under the old rules
        Product p = saveProduct("963", ProductStatus.DOUBTFUL);
        p.setIngredients("sugar, soy lecithin (emulsifier), vanillin, artificial flavor");
        p.setFlaggedIngredients(new java.util.ArrayList<>(List.of("Lecithin", "Vanillin", "Artificial Flavors")));
        p.setVerdictReason("Lecithin: old reason");
        p.setExpiresAt(LocalDateTime.now().minusDays(1));
        productRepository.save(p);

        productScheduler.checkExpiredProducts();

        Product after = productRepository.findById(p.getId()).orElseThrow();
        assertEquals(ProductStatus.DOUBTFUL, after.getStatus());
        assertEquals(List.of("Artificial Flavors"), after.getFlaggedIngredients());
        assertFalse(after.getVerdictReason().contains("Lecithin"));
    }

    @Test
    void nightlyRecheck_reviewerVerdict_keepsItsReason() {
        ingredientRuleService.loadRules();
        // a reviewer approved HALAL from a manufacturer reply; rules alone still say doubtful
        Product p = saveProduct("964", ProductStatus.HALAL);
        p.setIngredients("sugar, gelatin");
        p.setVerdictReason("Manufacturer confirmed fish gelatin");
        p.setExpiresAt(LocalDateTime.now().minusDays(1));
        productRepository.save(p);

        productScheduler.checkExpiredProducts();

        Product after = productRepository.findById(p.getId()).orElseThrow();
        assertEquals(ProductStatus.HALAL, after.getStatus());
        assertEquals("Manufacturer confirmed fish gelatin", after.getVerdictReason());
    }

    @Test
    void nightlyRecheck_noChange_noNotificationOrHistory() {
        ingredientRuleService.loadRules();
        Product candy = saveProduct("962", ProductStatus.DOUBTFUL);
        candy.setIngredients("sugar, gelatin");
        candy.setExpiresAt(LocalDateTime.now().minusDays(1));
        productRepository.save(candy);

        productScheduler.checkExpiredProducts();

        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString(), anyString(), any());
        assertTrue(verdictHistoryRepository.findByProductOrderByChangedAtDesc(candy).isEmpty());
    }

    // ---- No-reply alert ----

    private void saveOutgoing(Product product, LocalDateTime sentAt) {
        ManufacturerEmail outgoing = new ManufacturerEmail();
        outgoing.setProduct(product);
        outgoing.setEmailType(EmailType.OUTGOING);
        outgoing.setSentAt(sentAt);
        manufacturerEmailRepository.save(outgoing);
    }

    @Test
    void noReplyAlert_oldReplyBeforeReAsk_stillAlerts() {
        Product p = saveProduct("951", ProductStatus.DOUBTFUL, "Re-ask Co", "info@reask.com");
        ManufacturerEmail oldReply = saveReply(p, ProductStatus.HALAL, ReviewStatus.APPROVED);
        oldReply.setReceivedAt(LocalDateTime.now().minusMonths(4));
        manufacturerEmailRepository.save(oldReply);
        saveOutgoing(p, LocalDateTime.now().minusDays(8)); // the re-ask, ignored for 8 days

        productScheduler.alertAdminsForNoReply();

        verify(emailService).sendEmail(anyString(), contains("Test Product 951"), anyString());
        assertTrue(manufacturerEmailRepository.existsByProductAndEmailType(p, EmailType.ADMIN_ALERT));
    }

    @Test
    void noReplyAlert_replyAfterEmail_doesNotAlert() {
        Product p = saveProduct("952", ProductStatus.DOUBTFUL, "Replied Co", "info@replied.com");
        saveOutgoing(p, LocalDateTime.now().minusDays(8));
        saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING); // received now, after the email

        productScheduler.alertAdminsForNoReply();

        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString());
        assertFalse(manufacturerEmailRepository.existsByProductAndEmailType(p, EmailType.ADMIN_ALERT));
    }

    @Test
    void claimSend_onlyFirstClaimWins() {
        Product p = saveProduct("955", ProductStatus.DOUBTFUL, "Claim Co", "info@claim.com");
        LocalDateTime previousSentAt = LocalDateTime.now().minusMonths(4).truncatedTo(ChronoUnit.MICROS);
        saveOutgoing(p, previousSentAt);
        Long id = manufacturerEmailRepository.findByProductAndEmailType(p, EmailType.OUTGOING).get(0).getId();
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

        assertEquals(1, manufacturerEmailRepository.claimSend(id, previousSentAt, now));
        assertEquals(0, manufacturerEmailRepository.claimSend(id, previousSentAt, now), "second scan must lose");

        // give-back after a failed send restores the old time
        assertEquals(1, manufacturerEmailRepository.claimSend(id, now, previousSentAt));
        assertEquals(previousSentAt, manufacturerEmailRepository.findById(id).orElseThrow().getSentAt());
    }

    @Test
    void noReplyList_showsIgnoredReAskButNotAnsweredEmail() throws Exception {
        setRole(UserRole.ADMIN);
        Product reAsked = saveProduct("953", ProductStatus.DOUBTFUL, "Re-ask Co", "info@reask.com");
        ManufacturerEmail oldReply = saveReply(reAsked, ProductStatus.HALAL, ReviewStatus.APPROVED);
        oldReply.setReceivedAt(LocalDateTime.now().minusMonths(4));
        manufacturerEmailRepository.save(oldReply);
        saveOutgoing(reAsked, LocalDateTime.now().minusDays(8));

        Product answered = saveProduct("954", ProductStatus.DOUBTFUL, "Replied Co", "info@replied.com");
        saveOutgoing(answered, LocalDateTime.now().minusDays(8));
        saveReply(answered, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(get("/api/admin/outreach/no-reply").header("Authorization", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(reAsked.getId()));
    }

    @Test
    void regularUser_cannotReviewReplies() throws Exception {
        Product p = saveProduct("907", ProductStatus.DOUBTFUL);
        ManufacturerEmail reply = saveReply(p, ProductStatus.HALAL, ReviewStatus.PENDING);

        mockMvc.perform(get("/api/admin/replies/pending").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/replies/" + reply.getId() + "/approve").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());
    }

    // ---- Account deletion ----

    private AppUser saveOtherUser(UserRole role, String supabaseId) {
        AppUser other = new AppUser();
        other.setEmail("deleteme@example.com");
        other.setPassword("supabase-managed");
        other.setRole(role);
        other.setSupabaseId(supabaseId);
        return appUserRepository.save(other);
    }

    @Test
    void sync_storesSupabaseId() throws Exception {
        mockMvc.perform(post("/api/auth/sync").header("Authorization", TOKEN)).andExpect(status().isOk());
        assertEquals("uid-tester", appUserRepository.findByEmail(USER_EMAIL).orElseThrow().getSupabaseId());
    }

    @Test
    void deleteOwnAccount_removesDataAndSupabaseLogin() throws Exception {
        AppUser user = appUserRepository.findByEmail(USER_EMAIL).orElseThrow();
        Product p = saveProduct("990", ProductStatus.DOUBTFUL);
        Waitlist entry = new Waitlist();
        entry.setProduct(p);
        entry.setUser(user);
        waitlistRepository.save(entry);
        DeviceToken device = new DeviceToken();
        device.setFid("fid-del");
        device.setUser(user);
        deviceTokenRepository.save(device);

        mockMvc.perform(delete("/api/auth/account").header("Authorization", TOKEN))
                .andExpect(status().isOk());

        verify(supabaseAdminService).deleteUser("uid-tester");
        assertTrue(appUserRepository.findByEmail(USER_EMAIL).isEmpty());
        assertEquals(0, waitlistRepository.count());
        assertEquals(0, deviceTokenRepository.count());
        assertTrue(productRepository.findById(p.getId()).isPresent());
    }

    @Test
    void deleteOwnAccount_scholarIsRejected() throws Exception {
        setRole(UserRole.SCHOLAR);
        mockMvc.perform(delete("/api/auth/account").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        verify(supabaseAdminService, never()).deleteUser(anyString());
        assertTrue(appUserRepository.findByEmail(USER_EMAIL).isPresent());
    }

    @Test
    void deleteOwnAccount_supabaseFailure_deletesNothing() throws Exception {
        doThrow(new RuntimeException("down")).when(supabaseAdminService).deleteUser("uid-tester");
        mockMvc.perform(delete("/api/auth/account").header("Authorization", TOKEN))
                .andExpect(status().isBadGateway());
        assertTrue(appUserRepository.findByEmail(USER_EMAIL).isPresent());
    }

    @Test
    void adminDeletesScholar_keepsVerdictHistoryWithoutPerson() throws Exception {
        setRole(UserRole.ADMIN);
        AppUser scholar = saveOtherUser(UserRole.SCHOLAR, "uid-scholar");
        Product p = saveProduct("991", ProductStatus.HALAL);
        VerdictHistory h = new VerdictHistory();
        h.setProduct(p);
        h.setChangedBy(scholar);
        h.setPreviousStatus(ProductStatus.DOUBTFUL);
        h.setNewStatus(ProductStatus.HALAL);
        verdictHistoryRepository.save(h);

        mockMvc.perform(delete("/api/admin/users/deleteme@example.com").header("Authorization", TOKEN))
                .andExpect(status().isOk());

        verify(supabaseAdminService).deleteUser("uid-scholar");
        assertTrue(appUserRepository.findByEmail("deleteme@example.com").isEmpty());
        List<VerdictHistory> history = verdictHistoryRepository.findByProductOrderByChangedAtDesc(p);
        assertEquals(1, history.size());
        assertNull(history.get(0).getChangedBy());
    }

    @Test
    void adminCannotDeleteAdminOrSelf_andScholarCannotDeleteOthers() throws Exception {
        saveOtherUser(UserRole.ADMIN, "uid-admin2");
        setRole(UserRole.SCHOLAR);
        mockMvc.perform(delete("/api/admin/users/deleteme@example.com").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());

        setRole(UserRole.ADMIN);
        mockMvc.perform(delete("/api/admin/users/deleteme@example.com").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/admin/users/" + USER_EMAIL).header("Authorization", TOKEN))
                .andExpect(status().isBadRequest());
        verify(supabaseAdminService, never()).deleteUser(anyString());
    }
}