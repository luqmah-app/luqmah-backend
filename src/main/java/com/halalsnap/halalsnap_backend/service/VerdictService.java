package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.*;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.VerdictHistoryRepository;
import com.halalsnap.halalsnap_backend.repository.WaitlistRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class VerdictService {
    private final ProductRepository productRepository;
    private final WaitlistRepository waitlistRepository;
    private final AppUserRepository appUserRepository;
    private final VerdictHistoryRepository verdictHistoryRepository;
    private final EmailService emailService;
    private final PushService pushService;

    public VerdictService(ProductRepository productRepository, WaitlistRepository waitlistRepository,
                          AppUserRepository appUserRepository, VerdictHistoryRepository verdictHistoryRepository,
                          EmailService emailService, PushService pushService) {
        this.productRepository = productRepository;
        this.waitlistRepository = waitlistRepository;
        this.appUserRepository = appUserRepository;
        this.verdictHistoryRepository = verdictHistoryRepository;
        this.emailService = emailService;
        this.pushService = pushService;
    }

    public void overrideVerdict(Long productId, ProductStatus newStatus, String email) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ProductStatus oldStatus = product.getStatus();

        product.setStatus(newStatus);
        productRepository.save(product);

        VerdictHistory history = new VerdictHistory();
        history.setProduct(product);
        history.setChangedBy(user);
        history.setPreviousStatus(oldStatus);
        history.setNewStatus(newStatus);
        verdictHistoryRepository.save(history);

        notifyWaitlist(product, newStatus);
    }

    /**
     * Emails and pushes everyone waiting on this product, then clears the waitlist.
     * Used by admin overrides and by the manufacturer reply loop.
     */
    public void notifyWaitlist(Product product, ProductStatus newStatus) {
        List<Waitlist> waitlist = waitlistRepository.findAllByProduct(product);
        for (Waitlist entry : waitlist) {
            AppUser waitingUser = entry.getUser();

            String subject = "HalalSnap: Verdict update for " + product.getName();
            String body = "The verdict for " + product.getName() + " has been updated to " + newStatus + ".";
            emailService.sendEmail(waitingUser.getEmail(), subject, body);

            pushService.sendToUser(
                    waitingUser,
                    "Verdict updated",
                    product.getName() + " is now " + newStatus,
                    Map.of("productId", String.valueOf(product.getId()))
            );
        }

        waitlistRepository.deleteAll(waitlist);
    }

    public List<VerdictHistory> getHistory(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return verdictHistoryRepository.findByProductOrderByChangedAtDesc(product);
    }
}