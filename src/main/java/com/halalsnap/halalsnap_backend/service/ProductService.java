package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.dto.AiAnalysisResponse;
import com.halalsnap.halalsnap_backend.dto.EmailDraftRequest;
import com.halalsnap.halalsnap_backend.dto.EmailDraftResponse;
import com.halalsnap.halalsnap_backend.dto.OpenFoodFactsResponse;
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
import java.util.Map;
import java.util.Optional;

@Service
public class ProductService {
    private final ProductRepository productRepository;
    private final RestClient restClient;
    private final EmailService emailService;
    private final ManufacturerEmailRepository emailRepository;

    @Value("${ai.service.url}")
    private String aiServiceUrl;

    public ProductService(ProductRepository productRepository, ManufacturerEmailRepository emailRepository, EmailService emailService) {
        this.productRepository = productRepository;
        this.emailRepository = emailRepository;
        this.restClient = RestClient.create();
        this.emailService = emailService;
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
        product.setExpiresAt(LocalDateTime.now().plusMonths(2));

        Product saved = productRepository.save(product);

        if (saved.getIngredients() != null && !saved.getIngredients().isEmpty()) {
            try {
                AiAnalysisResponse analysis = restClient.post()
                        .uri(aiServiceUrl + "/analyze")
                        .body(Map.of("ingredients", saved.getIngredients()))
                        .retrieve()
                        .body(AiAnalysisResponse.class);

                if (analysis != null) {
                    saved.setStatus(ProductStatus.valueOf(analysis.getVerdict()));
                    saved.setVerdictReason(analysis.getReason());
                    saved.setFlaggedIngredients(analysis.getFlaggedIngredients());
                    saved = productRepository.save(saved);

                    boolean emailAlreadySent = emailRepository.existsByProductAndEmailType(saved, EmailType.OUTGOING);

                    if (saved.getStatus() == ProductStatus.DOUBTFUL
                            && saved.getManufacturerEmail() != null
                            && !emailAlreadySent) {

                        EmailDraftRequest draftRequest = new EmailDraftRequest(
                                saved.getName(),
                                saved.getCompany(),
                                analysis.getFlaggedIngredients()
                        );

                        EmailDraftResponse draftResponse = restClient.post()
                                .uri(aiServiceUrl + "/draft-email")
                                .body(draftRequest)
                                .retrieve()
                                .body(EmailDraftResponse.class);

                        if (draftResponse != null) {
                            emailService.sendEmail(
                                    saved.getManufacturerEmail(),
                                    "Halal Status Inquiry - " + saved.getName(),
                                    draftResponse.getEmailBody()
                            );

                            ManufacturerEmail emailRecord = new ManufacturerEmail();
                            emailRecord.setProduct(saved);
                            emailRecord.setEmailType(EmailType.OUTGOING);
                            emailRecord.setSubject("Halal Status Inquiry - " + saved.getName());
                            emailRecord.setBody(draftResponse.getEmailBody());
                            emailRecord.setSentAt(LocalDateTime.now());
                            emailRepository.save(emailRecord);
                        }
                    }
                }
            } catch (Exception e) {
                System.err.println("AI service error: " + e.getMessage());
            }
        }

        return saved;
    }
}