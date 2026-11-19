package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.exception.BadRequestException;
import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.*;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.VerdictHistoryRepository;
import com.halalsnap.halalsnap_backend.repository.WaitlistRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class VerdictService {
    private final ProductRepository productRepository;
    private final WaitlistRepository waitlistRepository;
    private final AppUserRepository appUserRepository;
    private final VerdictHistoryRepository verdictHistoryRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final EmailService emailService;
    private final PushService pushService;

    public VerdictService(ProductRepository productRepository, WaitlistRepository waitlistRepository,
                          AppUserRepository appUserRepository, VerdictHistoryRepository verdictHistoryRepository,
                          ManufacturerEmailRepository manufacturerEmailRepository,
                          EmailService emailService, PushService pushService) {
        this.productRepository = productRepository;
        this.waitlistRepository = waitlistRepository;
        this.appUserRepository = appUserRepository;
        this.verdictHistoryRepository = verdictHistoryRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.emailService = emailService;
        this.pushService = pushService;
    }

    public void overrideVerdict(Long productId, ProductStatus newStatus, String reason, String email) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ProductStatus oldStatus = product.getStatus();

        product.setStatus(newStatus);
        // without a new reason, the old one would contradict the new verdict
        if (reason != null && !reason.isBlank()) {
            product.setVerdictReason(reason.trim());
        }
        // a human decided, so it's no longer waiting on a re-check
        product.setReVerifying(false);
        productRepository.save(product);

        // same verdict: nothing to record or announce, and keep people on the waitlist
        if (oldStatus == newStatus) {
            return;
        }

        VerdictHistory history = new VerdictHistory();
        history.setProduct(product);
        history.setChangedBy(user);
        history.setPreviousStatus(oldStatus);
        history.setNewStatus(newStatus);
        verdictHistoryRepository.save(history);

        notifyWaitlist(product, newStatus);
    }

    /**
     * Applies a reviewed manufacturer reply. status is the reviewer's verdict (null = take the AI
     * suggestion); reason falls back to the AI's reason. Clears reVerifying, records history and
     * notifies the waitlist only when the verdict actually changes.
     */
    @Transactional
    public Product approveReply(Long replyId, ProductStatus status, String reason, String reviewerEmail) {
        ManufacturerEmail reply = pendingReply(replyId);

        ProductStatus finalStatus = status != null ? status : reply.getSuggestedStatus();
        if (finalStatus == null) {
            throw new BadRequestException("No AI suggestion for this reply; pass a status");
        }

        AppUser reviewer = appUserRepository.findByEmail(reviewerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // claim the reply first; a second approve/reject racing this one gets "already reviewed"
        claimReview(replyId, ReviewStatus.APPROVED, reviewerEmail);

        Product product = reply.getProduct();
        ProductStatus oldStatus = product.getStatus();

        product.setStatus(finalStatus);
        product.setVerdictReason(reason != null ? reason : reply.getSuggestedReason());
        product.setReVerifying(false);
        productRepository.save(product);

        if (oldStatus != finalStatus) {
            VerdictHistory history = new VerdictHistory();
            history.setProduct(product);
            history.setChangedBy(reviewer);
            history.setPreviousStatus(oldStatus);
            history.setNewStatus(finalStatus);
            verdictHistoryRepository.save(history);

            notifyWaitlist(product, finalStatus);
        }
        return product;
    }

    /** Dismisses a reply without touching the product. */
    public void rejectReply(Long replyId, String reviewerEmail) {
        pendingReply(replyId);
        claimReview(replyId, ReviewStatus.REJECTED, reviewerEmail);
    }

    public List<ManufacturerEmail> pendingReplies() {
        return manufacturerEmailRepository
                .findByEmailTypeAndReviewStatusOrderByReceivedAtAsc(EmailType.INCOMING, ReviewStatus.PENDING);
    }

    private ManufacturerEmail pendingReply(Long replyId) {
        ManufacturerEmail reply = manufacturerEmailRepository.findById(replyId)
                .filter(email -> email.getEmailType() == EmailType.INCOMING)
                .orElseThrow(() -> new ResourceNotFoundException("Reply not found"));
        if (reply.getReviewStatus() != ReviewStatus.PENDING) {
            throw new BadRequestException("Reply has already been reviewed");
        }
        return reply;
    }

    private void claimReview(Long replyId, ReviewStatus decision, String reviewerEmail) {
        int claimed = manufacturerEmailRepository.claimReview(
                replyId, decision, reviewerEmail, LocalDateTime.now(), ReviewStatus.PENDING);
        if (claimed == 0) {
            throw new BadRequestException("Reply has already been reviewed");
        }
    }

    /**
     * Emails and pushes everyone waiting on this product, then clears the waitlist.
     * Used by admin overrides and by the manufacturer reply loop.
     */
    public void notifyWaitlist(Product product, ProductStatus newStatus) {
        List<Waitlist> waitlist = waitlistRepository.findAllByProduct(product);
        for (Waitlist entry : waitlist) {
            AppUser waitingUser = entry.getUser();

            String subject = "Luqmah: Verdict update for " + product.getName();
            String body = "The verdict for " + product.getName() + " has been updated to " + newStatus + ".";
            String html = EmailLayout.verdictUpdate(product.getName(), newStatus);
            emailService.sendEmail(waitingUser.getEmail(), subject, body, html, null);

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