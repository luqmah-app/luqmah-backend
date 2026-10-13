package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.dto.OpenFoodFactsResponse;
import com.halalsnap.halalsnap_backend.model.DataSource;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class ProductService {
    private final ProductRepository productRepository;
    private final RestClient restClient;
    private final EmailService emailService;
    private final ManufacturerEmailRepository emailRepository;
    private final IngredientRuleService ingredientRuleService;
    private final CompanyContactService companyContactService;

    // master switch for automatic outreach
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
        return existingProduct.orElseGet(() -> fetchFromOpenFoodFacts(barcode));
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

        Product saved = productRepository.save(product);

        if (saved.getIngredients() != null && !saved.getIngredients().isEmpty()) {
            IngredientRuleService.VerdictResult verdict =
                    ingredientRuleService.evaluate(saved.getIngredients());

            saved.setStatus(verdict.status());
            saved.setVerdictReason(verdict.reason());
            saved.setFlaggedIngredients(verdict.flaggedIngredients());

            // doubtful and no contact yet: find the manufacturer's email
            boolean contactTrusted = false;
            if (saved.getStatus() == ProductStatus.DOUBTFUL && saved.getManufacturerEmail() == null) {
                Optional<CompanyContactService.ContactPick> pick =
                        companyContactService.resolve(saved.getCompany());
                if (pick.isPresent()) {
                    saved.setManufacturerEmail(pick.get().email());
                    contactTrusted = pick.get().autoSend();
                }
            }

            saved = productRepository.save(saved);

            boolean emailAlreadySent = emailRepository.existsByProductAndEmailType(saved, EmailType.OUTGOING);

            if (outreachAutoSend
                    && contactTrusted
                    && saved.getStatus() == ProductStatus.DOUBTFUL
                    && saved.getManufacturerEmail() != null
                    && !emailAlreadySent) {

                String subject = "Halal Status Inquiry - " + saved.getName();
                String body = emailService.buildManufacturerEmail(
                        saved.getName(),
                        saved.getCompany(),
                        verdict.flaggedIngredients()
                );

                String replyTo = emailService.buildReplyToAddress(saved.getId());
                boolean sent = emailService.sendEmail(saved.getManufacturerEmail(), subject, body, replyTo);

                if (sent) {
                    ManufacturerEmail emailRecord = new ManufacturerEmail();
                    emailRecord.setProduct(saved);
                    emailRecord.setEmailType(EmailType.OUTGOING);
                    emailRecord.setSubject(subject);
                    emailRecord.setBody(body);
                    emailRecord.setSentAt(LocalDateTime.now());
                    emailRepository.save(emailRecord);
                }
            }
        }

        return saved;
    }
}