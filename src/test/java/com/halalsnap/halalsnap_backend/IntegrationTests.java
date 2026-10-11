package com.halalsnap.halalsnap_backend;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.WaitlistRepository;
import com.halalsnap.halalsnap_backend.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @MockitoBean
    private JwtService jwtService;

    private MockMvc mockMvc;

    private static final String TOKEN = "Bearer test-token";
    private static final String USER_EMAIL = "tester@example.com";

    @BeforeEach
    void setUp() {
        mockMvc = webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        // delete children before parents to respect foreign keys
        waitlistRepository.deleteAll();
        productRepository.deleteAll();
        appUserRepository.deleteAll();

        AppUser user = new AppUser();
        user.setEmail(USER_EMAIL);
        user.setPassword("supabase-managed");
        user.setRole(UserRole.USER);
        appUserRepository.save(user);

        when(jwtService.extractUsername("test-token")).thenReturn(USER_EMAIL);
        when(jwtService.isTokenValid(eq("test-token"), anyString())).thenReturn(true);
        when(jwtService.isEmailVerified("test-token")).thenReturn(true);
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
}