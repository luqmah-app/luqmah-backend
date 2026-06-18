package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.dto.EmailDraftRequest;
import com.halalsnap.halalsnap_backend.dto.EmailDraftResponse;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.service.EmailService;
import com.halalsnap.halalsnap_backend.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final EmailService emailService;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final RestClient restClient = RestClient.create();

    public ProductController(ProductService productService, ProductRepository productRepository,
                             EmailService emailService, ManufacturerEmailRepository manufacturerEmailRepository) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.emailService = emailService;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getById(@PathVariable Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        return ResponseEntity.ok(product);
    }

    @GetMapping("/scan/{barcode}")
    public ResponseEntity<Product> scan(@PathVariable String barcode) {
        Product product = productService.scanProduct(barcode);
        if (product == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(product);
    }

    @GetMapping("/search")
    public ResponseEntity<List<Product>> search(@RequestParam String query) {
        List<Product> results = productRepository
                .findByNameContainingIgnoreCaseOrCompanyContainingIgnoreCaseOrBarcodeContaining(
                        query, query, query
                );
        return ResponseEntity.ok(results);
    }

    @PatchMapping("/{productId}/manufacturer-email")
    public ResponseEntity<String> updateManufacturerEmail(
            @PathVariable Long productId,
            @RequestParam String email) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        product.setManufacturerEmail(email);
        productRepository.save(product);
        return ResponseEntity.ok("Manufacturer email updated");
    }

    @PostMapping("/{productId}/send-manufacturer-email")
    public ResponseEntity<String> sendManufacturerEmail(@PathVariable Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        if (product.getManufacturerEmail() == null) {
            return ResponseEntity.badRequest().body("No manufacturer email set for this product");
        }

        if (product.getStatus() != ProductStatus.DOUBTFUL) {
            return ResponseEntity.badRequest().body("Product is not DOUBTFUL");
        }

        if (manufacturerEmailRepository.existsByProductAndEmailType(product, EmailType.OUTGOING)) {
            return ResponseEntity.badRequest().body("Manufacturer has already been contacted for this product");
        }

        EmailDraftRequest draftRequest = new EmailDraftRequest(
                product.getName(),
                product.getCompany(),
                List.of("ingredients requiring clarification")
        );

        EmailDraftResponse draftResponse = restClient.post()
                .uri("http://localhost:8000/draft-email")
                .body(draftRequest)
                .retrieve()
                .body(EmailDraftResponse.class);

        if (draftResponse != null) {
            emailService.sendEmail(
                    product.getManufacturerEmail(),
                    "Halal Status Inquiry - " + product.getName(),
                    draftResponse.getEmailBody()
            );

            ManufacturerEmail emailRecord = new ManufacturerEmail();
            emailRecord.setProduct(product);
            emailRecord.setEmailType(EmailType.OUTGOING);
            emailRecord.setSubject("Halal Status Inquiry - " + product.getName());
            emailRecord.setBody(draftResponse.getEmailBody());
            emailRecord.setSentAt(LocalDateTime.now());
            manufacturerEmailRepository.save(emailRecord);
        }

        return ResponseEntity.ok("Manufacturer email sent");
    }
}