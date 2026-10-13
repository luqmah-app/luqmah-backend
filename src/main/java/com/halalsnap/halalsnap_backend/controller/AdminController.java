package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AppUserRepository appUserRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;

    public AdminController(AppUserRepository appUserRepository,
                           ManufacturerEmailRepository manufacturerEmailRepository) {
        this.appUserRepository = appUserRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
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
     * Doubtful products we emailed that have no manufacturer reply yet, oldest first.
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
                    return product != null
                            && product.getStatus() == ProductStatus.DOUBTFUL
                            && !manufacturerEmailRepository.existsByProductAndEmailType(product, EmailType.INCOMING);
                })
                .map(outgoing -> toRow(outgoing, now))
                .toList();

        return ResponseEntity.ok(result);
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
}