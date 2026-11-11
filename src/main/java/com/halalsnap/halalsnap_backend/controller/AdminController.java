package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.exception.BadRequestException;
import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.CompanyContact;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.service.AccountService;
import com.halalsnap.halalsnap_backend.service.CompanyContactService;
import com.halalsnap.halalsnap_backend.service.VerdictService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final String UNKNOWN_COMPANY = "Unknown";

    private final AppUserRepository appUserRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final ProductRepository productRepository;
    private final CompanyContactService companyContactService;
    private final VerdictService verdictService;
    private final AccountService accountService;

    public AdminController(AppUserRepository appUserRepository,
                           ManufacturerEmailRepository manufacturerEmailRepository,
                           ProductRepository productRepository,
                           CompanyContactService companyContactService,
                           VerdictService verdictService,
                           AccountService accountService) {
        this.appUserRepository = appUserRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.productRepository = productRepository;
        this.companyContactService = companyContactService;
        this.verdictService = verdictService;
        this.accountService = accountService;
    }

    /** Deletes a scholar's or shopper's account (data and Supabase login). Admin accounts can't be deleted. */
    @DeleteMapping("/users/{email}")
    public ResponseEntity<Map<String, String>> deleteUser(@PathVariable String email) {
        AppUser target = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String adminEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        accountService.deleteByAdmin(target, adminEmail);
        return ResponseEntity.ok(Map.of("status", "deleted"));
    }

    @PatchMapping("/users/{email}/role")
    public ResponseEntity<Map<String, String>> updateRole(
            @PathVariable String email,
            @RequestParam UserRole role) {

        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        user.setRole(role);
        appUserRepository.save(user);

        return ResponseEntity.ok(Map.of(
                "email", user.getEmail(),
                "role", user.getRole().name()
        ));
    }

    /**
     * Doubtful products we emailed that have no manufacturer reply since that email, oldest first.
     * Use it to spot bad emails and fix them.
     */
    @GetMapping("/outreach/no-reply")
    public ResponseEntity<List<NoReplyOutreach>> noReplyOutreach() {
        LocalDateTime now = LocalDateTime.now();

        List<NoReplyOutreach> result = manufacturerEmailRepository
                .findByEmailTypeOrderBySentAtAsc(EmailType.OUTGOING)
                .stream()
                .filter(outgoing -> {
                    Product product = outgoing.getProduct();
                    // only a reply to this email counts; an older reply doesn't answer a re-ask
                    return product != null
                            && product.getStatus() == ProductStatus.DOUBTFUL
                            && outgoing.getSentAt() != null
                            && !manufacturerEmailRepository.existsByProductAndEmailTypeAndReceivedAtAfter(
                                    product, EmailType.INCOMING, outgoing.getSentAt());
                })
                .map(outgoing -> toRow(outgoing, now))
                .toList();

        return ResponseEntity.ok(result);
    }

    /**
     * Doubtful products that have a manufacturer email but no outreach sent yet,
     * e.g. Hunter picks waiting for an ADMIN or SCHOLAR to send, or auto-send turned off.
     */
    @GetMapping("/outreach/pending")
    public ResponseEntity<List<PendingOutreach>> pendingOutreach() {
        List<PendingOutreach> result = productRepository
                .findByStatusAndManufacturerEmailIsNotNull(ProductStatus.DOUBTFUL)
                .stream()
                .filter(product -> !manufacturerEmailRepository.existsByProductAndEmailType(product, EmailType.OUTGOING))
                .map(product -> new PendingOutreach(
                        product.getId(),
                        product.getName(),
                        product.getCompany(),
                        product.getBarcode(),
                        product.getManufacturerEmail()))
                .toList();

        return ResponseEntity.ok(result);
    }

    /**
     * Doubtful products with no manufacturer email, grouped by company,
     * companies with the most products first. These need a contact found by hand.
     */
    @GetMapping("/outreach/missing-contact")
    public ResponseEntity<List<MissingContactCompany>> missingContact() {
        Map<String, List<MissingContactProduct>> byCompany = productRepository
                .findByStatusAndManufacturerEmailIsNull(ProductStatus.DOUBTFUL)
                .stream()
                .collect(Collectors.groupingBy(
                        product -> product.getCompany() == null || product.getCompany().isBlank()
                                ? UNKNOWN_COMPANY
                                : product.getCompany().trim(),
                        Collectors.mapping(product -> new MissingContactProduct(
                                product.getId(),
                                product.getName(),
                                product.getBarcode()), Collectors.toList())));

        List<MissingContactCompany> result = byCompany.entrySet().stream()
                .map(entry -> new MissingContactCompany(entry.getKey(), entry.getValue().size(), entry.getValue()))
                .sorted(Comparator.comparingInt(MissingContactCompany::productCount).reversed()
                        .thenComparing(MissingContactCompany::company))
                .toList();

        return ResponseEntity.ok(result);
    }

    /** Manufacturer replies waiting for an ADMIN or SCHOLAR, oldest first, with the AI's suggestion. */
    @GetMapping("/replies/pending")
    public ResponseEntity<List<PendingReply>> pendingReplies() {
        List<PendingReply> result = verdictService.pendingReplies().stream()
                .map(reply -> new PendingReply(
                        reply.getId(),
                        reply.getProduct().getId(),
                        reply.getProduct().getName(),
                        reply.getProduct().getCompany(),
                        reply.getProduct().getStatus(),
                        reply.getSubject(),
                        reply.getBody(),
                        reply.getReceivedAt(),
                        reply.getSuggestedStatus(),
                        reply.getSuggestedReason()))
                .toList();
        return ResponseEntity.ok(result);
    }

    /**
     * Applies a reply's verdict. Leave status out to accept the AI suggestion, or pass one to
     * set a different verdict. reason is optional and defaults to the AI's reason.
     */
    @PostMapping("/replies/{replyId}/approve")
    public ResponseEntity<Map<String, String>> approveReply(
            @PathVariable Long replyId,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) String reason) {
        String reviewer = SecurityContextHolder.getContext().getAuthentication().getName();
        Product product = verdictService.approveReply(replyId, status, reason, reviewer);
        return ResponseEntity.ok(Map.of(
                "productId", String.valueOf(product.getId()),
                "status", product.getStatus().name()
        ));
    }

    /** Dismisses a reply. The product keeps its current verdict. */
    @PostMapping("/replies/{replyId}/reject")
    public ResponseEntity<String> rejectReply(@PathVariable Long replyId) {
        String reviewer = SecurityContextHolder.getContext().getAuthentication().getName();
        verdictService.rejectReply(replyId, reviewer);
        return ResponseEntity.ok("Reply rejected");
    }

    @GetMapping("/company-contacts")
    public ResponseEntity<List<CompanyContact>> listCompanyContacts() {
        return ResponseEntity.ok(companyContactService.listAll());
    }

    /** Saves a human-checked email for a company. It beats Hunter from now on. */
    @PutMapping("/company-contacts")
    public ResponseEntity<CompanyContact> setCompanyContact(@RequestBody SetContactRequest request) {
        if (request == null || request.companyName() == null || request.companyName().isBlank()) {
            throw new BadRequestException("companyName is required");
        }
        if (request.email() == null || !request.email().contains("@")) {
            throw new BadRequestException("A valid email is required");
        }
        CompanyContact saved = companyContactService.saveManual(request.companyName(), request.email());
        return ResponseEntity.ok(saved);
    }

    private NoReplyOutreach toRow(ManufacturerEmail outgoing, LocalDateTime now) {
        Product product = outgoing.getProduct();
        long daysWaiting = outgoing.getSentAt() == null ? 0 : Duration.between(outgoing.getSentAt(), now).toDays();
        return new NoReplyOutreach(
                product.getId(),
                product.getName(),
                product.getCompany(),
                product.getManufacturerEmail(),
                outgoing.getSentAt(),
                daysWaiting
        );
    }

    public record NoReplyOutreach(Long productId, String productName, String company,
                                  String manufacturerEmail, LocalDateTime sentAt, long daysWaiting) {}

    public record PendingOutreach(Long productId, String productName, String company,
                                  String barcode, String manufacturerEmail) {}

    public record PendingReply(Long replyId, Long productId, String productName, String company,
                               ProductStatus currentStatus, String subject, String body, LocalDateTime receivedAt,
                               ProductStatus suggestedStatus, String suggestedReason) {}

    public record MissingContactCompany(String company, int productCount, List<MissingContactProduct> products) {}

    public record MissingContactProduct(Long productId, String productName, String barcode) {}

    public record SetContactRequest(String companyName, String email) {}
}