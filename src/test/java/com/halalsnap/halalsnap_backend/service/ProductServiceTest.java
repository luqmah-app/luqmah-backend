package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.model.CompanyContact;
import com.halalsnap.halalsnap_backend.model.ContactSource;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductServiceTest {

    private static final String INGREDIENTS = "sugar, gelatin";
    private static final IngredientRuleService.VerdictResult DOUBTFUL =
            new IngredientRuleService.VerdictResult(ProductStatus.DOUBTFUL, List.of("Gelatin"), "Contains gelatin", List.of());
    private static final IngredientRuleService.VerdictResult HALAL =
            new IngredientRuleService.VerdictResult(ProductStatus.HALAL, List.of(), "No flagged ingredients", List.of());

    private ProductRepository productRepository;
    private ManufacturerEmailRepository emailRepository;
    private EmailService emailService;
    private IngredientRuleService ingredientRuleService;
    private CompanyContactService companyContactService;
    private ProductService service;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        emailRepository = mock(ManufacturerEmailRepository.class);
        emailService = mock(EmailService.class);
        ingredientRuleService = mock(IngredientRuleService.class);
        companyContactService = mock(CompanyContactService.class);

        service = new ProductService(productRepository, emailRepository, emailService,
                ingredientRuleService, companyContactService);
        ReflectionTestUtils.setField(service, "outreachAutoSend", true);

        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendEmail(anyString(), anyString(), any(), any())).thenReturn(true);
        when(ingredientRuleService.evaluate(INGREDIENTS)).thenReturn(DOUBTFUL);
        when(emailRepository.claimSend(any(), any(), any())).thenReturn(1);
    }

    private Product product(String manufacturerEmail) {
        Product p = new Product();
        p.setId(1L);
        p.setName("Gummies");
        p.setCompany("Candy Co");
        p.setIngredients(INGREDIENTS);
        p.setStatus(ProductStatus.HALAL);
        p.setManufacturerEmail(manufacturerEmail);
        return p;
    }

    private ManufacturerEmail outgoingSent(LocalDateTime sentAt) {
        ManufacturerEmail email = new ManufacturerEmail();
        email.setEmailType(EmailType.OUTGOING);
        email.setSentAt(sentAt);
        return email;
    }

    private CompanyContact contact(ContactSource source) {
        CompanyContact contact = new CompanyContact();
        contact.setEmail("consumer@candyco.com");
        contact.setSource(source);
        return contact;
    }

    // ---- re-ask on scan ----

    @Test
    void reAsk_lastEmailOver3MonthsAgo_stillDoubtful_sendsAndMarksReVerifying() {
        Product p = product("consumer@candyco.com");
        ManufacturerEmail old = outgoingSent(LocalDateTime.now().minusMonths(4));
        when(emailRepository.findByProductAndEmailType(p, EmailType.OUTGOING)).thenReturn(List.of(old));

        service.reAskIfDue(p);

        verify(emailService).sendEmail(eq("consumer@candyco.com"), anyString(), any(), any());
        assertTrue(p.isReVerifying());
        assertEquals(ProductStatus.HALAL, p.getStatus(), "verdict must not change until a reviewer approves");
        assertTrue(old.getSentAt().isAfter(LocalDateTime.now().minusMinutes(1)), "outreach record send time restarts");
    }

    @Test
    void reAsk_lastEmailUnder3MonthsAgo_doesNothing() {
        Product p = product("consumer@candyco.com");
        when(emailRepository.findByProductAndEmailType(p, EmailType.OUTGOING))
                .thenReturn(List.of(outgoingSent(LocalDateTime.now().minusMonths(2))));

        service.reAskIfDue(p);

        verifyNoInteractions(emailService);
        assertFalse(p.isReVerifying());
    }

    @Test
    void reAsk_ingredientsNoLongerDoubtful_doesNothing() {
        Product p = product("consumer@candyco.com");
        when(ingredientRuleService.evaluate(INGREDIENTS)).thenReturn(HALAL);
        when(emailRepository.findByProductAndEmailType(p, EmailType.OUTGOING))
                .thenReturn(List.of(outgoingSent(LocalDateTime.now().minusMonths(4))));

        service.reAskIfDue(p);

        verifyNoInteractions(emailService);
    }

    @Test
    void reAsk_neverEmailed_doesNothing() {
        Product p = product("consumer@candyco.com");
        when(emailRepository.findByProductAndEmailType(p, EmailType.OUTGOING)).thenReturn(List.of());

        service.reAskIfDue(p);

        verifyNoInteractions(emailService);
    }

    @Test
    void reAsk_killSwitchOff_doesNothing() {
        ReflectionTestUtils.setField(service, "outreachAutoSend", false);
        Product p = product("consumer@candyco.com");

        service.reAskIfDue(p);

        verifyNoInteractions(emailService, emailRepository);
    }

    @Test
    void reAsk_sendFails_productNotMarkedReVerifying_andClaimGivenBack() {
        Product p = product("consumer@candyco.com");
        LocalDateTime previousSentAt = LocalDateTime.now().minusMonths(4);
        ManufacturerEmail old = outgoingSent(previousSentAt);
        old.setId(7L);
        when(emailService.sendEmail(anyString(), anyString(), any(), any())).thenReturn(false);
        when(emailRepository.findByProductAndEmailType(p, EmailType.OUTGOING)).thenReturn(List.of(old));

        service.reAskIfDue(p);

        assertFalse(p.isReVerifying());
        verify(productRepository, never()).save(any());
        verify(emailRepository).claimSend(eq(7L), any(), eq(previousSentAt));
    }

    @Test
    void reAsk_anotherScanClaimedFirst_doesNotSend() {
        Product p = product("consumer@candyco.com");
        when(emailRepository.claimSend(any(), any(), any())).thenReturn(0);
        when(emailRepository.findByProductAndEmailType(p, EmailType.OUTGOING))
                .thenReturn(List.of(outgoingSent(LocalDateTime.now().minusMonths(4))));

        service.reAskIfDue(p);

        verifyNoInteractions(emailService);
        assertFalse(p.isReVerifying());
    }

    // ---- saving a new barcode ----

    @Test
    void saveNewProduct_barcodeAlreadySaved_returnsEmpty() {
        when(productRepository.save(any(Product.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate barcode"));

        assertTrue(service.saveNewProduct(product(null)).isEmpty());
    }

    // ---- first send on a new product ----

    @Test
    void newProduct_manualContact_autoSends() {
        Product p = product(null);
        when(companyContactService.resolve("Candy Co")).thenReturn(Optional.of(contact(ContactSource.MANUAL)));

        service.applyRulesAndOutreach(p);

        assertEquals(ProductStatus.DOUBTFUL, p.getStatus());
        verify(emailService).sendEmail(eq("consumer@candyco.com"), anyString(), any(), any());
        verify(emailRepository).save(argThat(e -> e.getEmailType() == EmailType.OUTGOING));
    }

    @Test
    void newProduct_hunterContact_savesEmailButWaitsForApproval() {
        Product p = product(null);
        when(companyContactService.resolve("Candy Co")).thenReturn(Optional.of(contact(ContactSource.HUNTER)));

        service.applyRulesAndOutreach(p);

        assertEquals("consumer@candyco.com", p.getManufacturerEmail());
        verifyNoInteractions(emailService);
    }

    @Test
    void newProduct_manualContact_killSwitchOff_doesNotSend() {
        ReflectionTestUtils.setField(service, "outreachAutoSend", false);
        Product p = product(null);
        when(companyContactService.resolve("Candy Co")).thenReturn(Optional.of(contact(ContactSource.MANUAL)));

        service.applyRulesAndOutreach(p);

        verifyNoInteractions(emailService);
    }
}
