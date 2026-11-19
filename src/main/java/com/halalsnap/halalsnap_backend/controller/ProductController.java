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
import com.halalsnap.halalsnap_backend.service.ProductService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private static final Duration RESEND_COOLDOWN = Duration.ofDays(7);

    private final ProductService productService;
    private final ProductRepository productRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final ScanHistoryRepository scanHistoryRepository;
    private final AppUserRepository appUserRepository;
    private final CompanyContactService companyContactService;

    public ProductController(ProductService productService, ProductRepository productRepository,
                             ManufacturerEmailRepository manufacturerEmailRepository,
                             ScanHistoryRepository scanHistoryRepository, AppUserRepository appUserRepository,
                             CompanyContactService companyContactService) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.scanHistoryRepository = scanHistoryRepository;
        this.appUserRepository = appUserRepository;
        this.companyContactService = companyContactService;
    }

    /** The logged-in user, or empty for guests. */
    private Optional<AppUser> currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return appUserRepository.findByEmail(auth.getName());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getById(@PathVariable Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return ResponseEntity.ok(product);
    }

    @GetMapping("/scan/{barcode}")
    public ResponseEntity<Product> scan(@PathVariable String barcode) {
        Product product = productService.scanProduct(barcode);
        if (product == null) {
            return ResponseEntity.notFound().build();
        }

        // JwtFilter already verified the token; guests have no user here
        currentUser().ifPresent(user -> {
            if (!scanHistoryRepository.existsByUserAndProduct(user, product)) {
                ScanHistory history = new ScanHistory();
                history.setUser(user);
                history.setProduct(product);
                history.setScannedAt(LocalDateTime.now());
                scanHistoryRepository.save(history);
            }
        });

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
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AppUser user = currentUser()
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

        // one email per product per week, so repeated clicks can't spam a manufacturer
        LocalDateTime lastSent = previous.isEmpty() ? null : previous.get(0).getSentAt();
        if (lastSent != null && lastSent.isAfter(LocalDateTime.now().minus(RESEND_COOLDOWN))) {
            return ResponseEntity.badRequest().body("Manufacturer was emailed on " + lastSent.toLocalDate()
                    + ". You can resend from " + lastSent.plus(RESEND_COOLDOWN).toLocalDate() + ".");
        }

        boolean sent = productService.sendOutreach(product, product.getFlaggedIngredients(),
                previous.isEmpty() ? null : previous.get(0));

        if (!sent) {
            return ResponseEntity.status(502).body("Email failed to send - not recorded. Check email service status.");
        }

        return ResponseEntity.ok(previous.isEmpty() ? "Manufacturer email sent" : "Manufacturer email resent");
    }
}