package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.dto.EmailDraftRequest;
import com.halalsnap.halalsnap_backend.dto.EmailDraftResponse;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.ScanHistory;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.ScanHistoryRepository;
import com.halalsnap.halalsnap_backend.service.EmailService;
import com.halalsnap.halalsnap_backend.service.JwtService;
import com.halalsnap.halalsnap_backend.service.ProductService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final EmailService emailService;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final ScanHistoryRepository scanHistoryRepository;
    private final AppUserRepository appUserRepository;
    private final JwtService jwtService;
    private final RestClient restClient = RestClient.create();

    @Value("${ai.service.url}")
    private String aiServiceUrl;

    public ProductController(ProductService productService, ProductRepository productRepository,
                             EmailService emailService, ManufacturerEmailRepository manufacturerEmailRepository,
                             ScanHistoryRepository scanHistoryRepository, AppUserRepository appUserRepository,
                             JwtService jwtService) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.emailService = emailService;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.scanHistoryRepository = scanHistoryRepository;
        this.appUserRepository = appUserRepository;
        this.jwtService = jwtService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getById(@PathVariable Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        return ResponseEntity.ok(product);
    }

    @GetMapping("/scan/{barcode}")
    public ResponseEntity<Product> scan(@PathVariable String barcode,
                                        @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Product product = productService.scanProduct(barcode);
        if (product == null) {
            return ResponseEntity.notFound().build();
        }

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                String token = authHeader.substring(7);
                String email = jwtService.extractUsername(token);
                Optional<AppUser> user = appUserRepository.findByEmail(email);

                if (user.isPresent() && !scanHistoryRepository.existsByUserAndProduct(user.get(), product)) {
                    ScanHistory history = new ScanHistory();
                    history.setUser(user.get());
                    history.setProduct(product);
                    history.setScannedAt(LocalDateTime.now());
                    scanHistoryRepository.save(history);
                }
            } catch (Exception e) {
                System.err.println("Could not log scan history: " + e.getMessage());
            }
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

    @GetMapping("/history")
    public ResponseEntity<List<Product>> getHistory(
            @RequestHeader("Authorization") String authHeader) {
        String token = authHeader.substring(7);
        String email = jwtService.extractUsername(token);
        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        List<ScanHistory> history = scanHistoryRepository.findByUserOrderByScannedAtDesc(user);

        List<Product> products = history.stream()
                .map(ScanHistory::getProduct)
                .toList();

        return ResponseEntity.ok(products);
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
                .uri(aiServiceUrl + "/draft-email")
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