package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.dto.OpenFoodFactsResponse;
import com.halalsnap.halalsnap_backend.model.CompanyContact;
import com.halalsnap.halalsnap_backend.model.ContactSource;
import com.halalsnap.halalsnap_backend.model.DataSource;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class ProductService {
    // a product scanned this long after the last email to its manufacturer gets asked again
    static final int REASK_AFTER_MONTHS = 3;

    private final ProductRepository productRepository;
    private final RestClient restClient;
    private final EmailService emailService;
    private final ManufacturerEmailRepository emailRepository;
    private final IngredientRuleService ingredientRuleService;
    private final CompanyContactService companyContactService;

    // master switch for automatic outreach (first send to manual contacts, and re-asks)
    @Value("${OUTREACH_AUTO_SEND:false}")
    private boolean outreachAutoSend;

    public ProductService(ProductRepository productRepository,
                          ManufacturerEmailRepository emailRepository,
                          EmailService emailService,
                          IngredientRuleService ingredientRuleService,
                          CompanyContactService companyContactService) {
        this.productRepository = productRepository;
        this.emailRepository = emailRepository;
        this.restClient = RestClient.create();
        this.emailService = emailService;
        this.ingredientRuleService = ingredientRuleService;
        this.companyContactService = companyContactService;
    }

    public Product scanProduct(String barcode) {
        Optional<Product> existingProduct = productRepository.findByBarcode(barcode);
        if (existingProduct.isPresent()) {
            reAskIfDue(existingProduct.get());
            return existingProduct.get();
        }
        return fetchFromOpenFoodFacts(barcode);
    }

    private Product fetchFromOpenFoodFacts(String barcode) {
        String url = "https://world.openfoodfacts.org/api/v0/product/" + barcode + ".json";

        OpenFoodFactsResponse response = restClient.get()
                .uri(url)
                .retrieve()
                .body(OpenFoodFactsResponse.class);

        if (response == null || response.getProduct() == null) {
            return null;
        }

        Product product = new Product();
        product.setBarcode(barcode);
        product.setName(response.getProduct().getProductName());
        product.setCompany(response.getProduct().getBrands());
        product.setIngredients(response.getProduct().getIngredientsText());
        product.setStatus(ProductStatus.UNKNOWN);
        product.setDataSource(DataSource.OPEN_FOOD_FACTS);
        product.setExpiresAt(LocalDateTime.now().plusMonths(2));

        Optional<Product> saved = saveNewProduct(product);
        if (saved.isEmpty()) {
            // another scan saved this barcode at the same moment; use that row
            return productRepository.findByBarcode(barcode).orElse(null);
        }
        return applyRulesAndOutreach(saved.get());
    }

    /** Saves a new product, or empty if the barcode already exists (barcode is unique). */
    Optional<Product> saveNewProduct(Product product) {
        try {
            return Optional.of(productRepository.save(product));
        } catch (DataIntegrityViolationException e) {
            return Optional.empty();
        }
    }

    /**
     * Sets the verdict for a newly saved product. If it is DOUBTFUL, finds a trusted contact and
     * auto-sends the first email only when that contact is manual (human-checked). Hunter picks
     * wait in the pending-outreach list for an ADMIN or SCHOLAR to send.
     */
    Product applyRulesAndOutreach(Product saved) {
        if (saved.getIngredients() == null || saved.getIngredients().isEmpty()) {
            return saved;
        }

        IngredientRuleService.VerdictResult verdict =
                ingredientRuleService.evaluate(saved.getIngredients());

        saved.setStatus(verdict.status());
        saved.setVerdictReason(verdict.reason());
        saved.setFlaggedIngredients(verdict.flaggedIngredients());
        saved.setDisclaimers(verdict.disclaimers());

        boolean manualContact = false;

        // doubtful and no contact yet: use a trusted email if we have one
        if (saved.getStatus() == ProductStatus.DOUBTFUL && saved.getManufacturerEmail() == null) {
            Optional<CompanyContact> contact = companyContactService.resolve(saved.getCompany());
            if (contact.isPresent()) {
                saved.setManufacturerEmail(contact.get().getEmail());
                manualContact = contact.get().getSource() == ContactSource.MANUAL;
            }
        }

        saved = productRepository.save(saved);

        if (outreachAutoSend
                && manualContact
                && saved.getStatus() == ProductStatus.DOUBTFUL
                && !emailRepository.existsByProductAndEmailType(saved, EmailType.OUTGOING)) {
            sendOutreach(saved, verdict.flaggedIngredients(), null);
        }

        return saved;
    }

    /**
     * Re-asks the manufacturer when a product is scanned 3+ months after the last email to it and
     * its ingredients still match a DOUBTFUL rule, to catch ingredient source changes. Covers any
     * saved contact (manual, or Hunter at the cutoff). A product never emailed is skipped: its
     * first send still goes through the pending list. The product keeps its verdict and is marked
     * reVerifying until a reviewer approves the new reply.
     */
    void reAskIfDue(Product product) {
        if (!outreachAutoSend
                || product.getManufacturerEmail() == null
                || product.getIngredients() == null
                || product.getIngredients().isEmpty()) {
            return;
        }

        Optional<ManufacturerEmail> lastEmail = emailRepository
                .findByProductAndEmailType(product, EmailType.OUTGOING)
                .stream()
                .filter(email -> email.getSentAt() != null)
                .max(Comparator.comparing(ManufacturerEmail::getSentAt));

        if (lastEmail.isEmpty()
                || lastEmail.get().getSentAt().isAfter(LocalDateTime.now().minusMonths(REASK_AFTER_MONTHS))) {
            return;
        }

        IngredientRuleService.VerdictResult verdict = ingredientRuleService.evaluate(product.getIngredients());
        if (verdict.status() != ProductStatus.DOUBTFUL) {
            return;
        }

        // claim the re-ask first so two scans at the same moment don't both send
        LocalDateTime previousSentAt = lastEmail.get().getSentAt();
        // microseconds, the DB's precision, so the give-back below matches what was stored
        LocalDateTime claimedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        if (emailRepository.claimSend(lastEmail.get().getId(), previousSentAt, claimedAt) == 0) {
            return;
        }

        if (sendOutreach(product, verdict.flaggedIngredients(), lastEmail.get())) {
            product.setReVerifying(true);
            productRepository.save(product);
        } else {
            // send failed: give the claim back so the next scan retries
            emailRepository.claimSend(lastEmail.get().getId(), claimedAt, previousSentAt);
        }
    }

    /**
     * Sends the outreach email and records it. Like a manual resend, a re-ask updates the
     * existing outreach record and clears old no-reply alerts, so the 7-day clock restarts.
     */
    public boolean sendOutreach(Product product, List<String> flaggedIngredients, ManufacturerEmail previous) {
        String subject = "Halal Status Inquiry - " + product.getName();
        String body = emailService.buildManufacturerEmail(
                product.getName(),
                product.getCompany(),
                flaggedIngredients
        );

        String replyTo = emailService.buildReplyToAddress(product.getId());
        boolean sent = emailService.sendEmail(product.getManufacturerEmail(), subject, body, replyTo);
        if (!sent) {
            return false;
        }

        ManufacturerEmail emailRecord = Objects.requireNonNullElseGet(previous, ManufacturerEmail::new);
        emailRecord.setProduct(product);
        emailRecord.setEmailType(EmailType.OUTGOING);
        emailRecord.setSubject(subject);
        emailRecord.setBody(body);
        emailRecord.setSentAt(LocalDateTime.now());
        emailRepository.save(emailRecord);

        if (previous != null) {
            emailRepository.deleteAll(emailRepository.findByProductAndEmailType(product, EmailType.ADMIN_ALERT));
        }
        return true;
    }
}
