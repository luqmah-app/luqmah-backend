package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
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
import com.halalsnap.halalsnap_backend.service.CompanyContactService;
import com.halalsnap.halalsnap_backend.service.EmailService;
import com.halalsnap.halalsnap_backend.service.JwtService;
import com.halalsnap.halalsnap_backend.service.ProductService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private static final Logger log = LoggerFactory.getLogger(ProductController.class);

    private final ProductService productService;
    private final ProductRepository productRepository;
    private final EmailService emailService;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final ScanHistoryRepository scanHistoryRepository;
    private final AppUserRepository appUserRepository;
    private final JwtService jwtService;
    private final CompanyContactService companyContactService;

    public ProductController(ProductService productService, ProductRepository productRepository,
                             EmailService emailService, ManufacturerEmailRepository manufacturerEmailRepository,
                             ScanHistoryRepository scanHistoryRepository, AppUserRepository appUserRepository,
                             JwtService jwtService, CompanyContactService companyContactService) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.emailService = emailService;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.scanHistoryRepository = scanHistoryRepository;
        this.appUserRepository = appUserRepository;
        this.jwtService = jwtService;
        this.companyContactService = companyContactService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getById(@PathVariable Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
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
                log.error("Could not log scan history: {}", e.getMessage());
            }
        }

        return ResponseEntity.ok(product);
    }

    @GetMapping("/search")
    public ResponseEntity<Page<Product>> search(@RequestParam String query,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Product> results = productRepository
                .findByNameContainingIgnoreCaseOrCompanyContainingIgnoreCaseOrBarcodeContaining(
                        query, query, query, pageable
                );
        return ResponseEntity.ok(results);
    }

    @GetMapping("/history")
    public ResponseEntity<Page<Product>> getHistory(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        String token = authHeader.substring(7);
        String email = jwtService.extractUsername(token);
        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Pageable pageable = PageRequest.of(page, size);
        Page<Product> products = scanHistoryRepository
                .findByUserOrderByScannedAtDesc(user, pageable)
                .map(ScanHistory::getProduct);

        return ResponseEntity.ok(products);
    }

    /**
     * Sets a product's manufacturer email. Pass saveForCompany (e.g. "Ferrero") to also save it
     * as that company's checked email, so future products from that company use it too.
     */
    @PatchMapping("/{productId}/manufacturer-email")
    public ResponseEntity<String> updateManufacturerEmail(
            @PathVariable Long productId,
            @RequestParam String email,
            @RequestParam(required = false) String saveForCompany) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        product.setManufacturerEmail(email);
        productRepository.save(product);

        if (saveForCompany != null && !saveForCompany.isBlank()) {
            companyContactService.saveManual(saveForCompany, email);
            return ResponseEntity.ok("Manufacturer email updated and saved for " + saveForCompany);
        }
        return ResponseEntity.ok("Manufacturer email updated");
    }

    /**
     * Sends the outreach email. If the manufacturer was already contacted, pass resend=true
     * (e.g. after fixing a bad email). A resend updates the existing outreach record's send time
     * and clears old no-reply alerts, so the 7-day no-reply clock restarts.
     */
    @PostMapping("/{productId}/send-manufacturer-email")
    public ResponseEntity<String> sendManufacturerEmail(@PathVariable Long productId,
                                                        @RequestParam(defaultValue = "false") boolean resend) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        if (product.getManufacturerEmail() == null) {
            return ResponseEntity.badRequest().body("No manufacturer email set for this product");
        }

        if (product.getStatus() != ProductStatus.DOUBTFUL) {
            return ResponseEntity.badRequest().body("Product is not DOUBTFUL");
        }

        List<ManufacturerEmail> previous = manufacturerEmailRepository
                .findByProductAndEmailType(product, EmailType.OUTGOING);

        if (!previous.isEmpty() && !resend) {
            return ResponseEntity.badRequest()
                    .body("Manufacturer has already been contacted for this product. Use resend=true to send again.");
        }

        String subject = "Halal Status Inquiry - " + product.getName();
        String body = emailService.buildManufacturerEmail(
                product.getName(),
                product.getCompany(),
                product.getFlaggedIngredients()
        );

        String replyTo = emailService.buildReplyToAddress(product.getId());
        boolean sent = emailService.sendEmail(product.getManufacturerEmail(), subject, body, replyTo);

        if (!sent) {
            return ResponseEntity.status(502).body("Email failed to send - not recorded. Check email service status.");
        }

        ManufacturerEmail emailRecord = previous.isEmpty() ? new ManufacturerEmail() : previous.get(0);
        emailRecord.setProduct(product);
        emailRecord.setEmailType(EmailType.OUTGOING);
        emailRecord.setSubject(subject);
        emailRecord.setBody(body);
        emailRecord.setSentAt(LocalDateTime.now());
        manufacturerEmailRepository.save(emailRecord);

        if (!previous.isEmpty()) {
            // restart the no-reply clock for the new address
            manufacturerEmailRepository.deleteAll(
                    manufacturerEmailRepository.findByProductAndEmailType(product, EmailType.ADMIN_ALERT));
        }

        return ResponseEntity.ok(previous.isEmpty() ? "Manufacturer email sent" : "Manufacturer email resent");
    }
}