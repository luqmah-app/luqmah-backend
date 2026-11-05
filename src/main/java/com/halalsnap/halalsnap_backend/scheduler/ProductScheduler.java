package com.halalsnap.halalsnap_backend.scheduler;

import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.VerdictHistory;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.VerdictHistoryRepository;
import com.halalsnap.halalsnap_backend.service.EmailService;
import com.halalsnap.halalsnap_backend.service.IngredientRuleService;
import com.halalsnap.halalsnap_backend.service.VerdictService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class ProductScheduler {

    private static final Logger log = LoggerFactory.getLogger(ProductScheduler.class);

    @Value("${ADMIN_ALERT_EMAIL:admin@luqmah.app}")
    private String adminAlertEmail;

    private final ProductRepository productRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final EmailService emailService;
    private final IngredientRuleService ingredientRuleService;
    private final VerdictHistoryRepository verdictHistoryRepository;
    private final VerdictService verdictService;

    public ProductScheduler(ProductRepository productRepository,
                            ManufacturerEmailRepository manufacturerEmailRepository,
                            EmailService emailService,
                            IngredientRuleService ingredientRuleService,
                            VerdictHistoryRepository verdictHistoryRepository,
                            VerdictService verdictService) {
        this.productRepository = productRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.emailService = emailService;
        this.ingredientRuleService = ingredientRuleService;
        this.verdictHistoryRepository = verdictHistoryRepository;
        this.verdictService = verdictService;
    }

    /**
     * Re-check expired products against the current rules table (free, no AI).
     * - Resolves to HALAL/HARAM  -> update verdict, extend expiry, clear re-verifying.
     * - Comes back DOUBTFUL      -> keep the last-known verdict, flag as re-verifying, extend expiry.
     *                              If it was already DOUBTFUL, refresh the flagged list and reason.
     * A changed verdict is recorded in verdict history and the waitlist is notified.
     * Nothing is ever reset to UNKNOWN.
     */
    @Scheduled(cron = "0 0 0 * * *")
    public void checkExpiredProducts() {
        List<Product> expiredProducts = productRepository
                .findByExpiresAtBeforeAndStatusNot(LocalDateTime.now(), ProductStatus.UNKNOWN);

        for (Product product : expiredProducts) {
            if (product.getIngredients() == null || product.getIngredients().isEmpty()) {
                product.setExpiresAt(LocalDateTime.now().plusMonths(2));
                productRepository.save(product);
                continue;
            }

            IngredientRuleService.VerdictResult verdict =
                    ingredientRuleService.evaluate(product.getIngredients());
            product.setDisclaimers(verdict.disclaimers());

            ProductStatus oldStatus = product.getStatus();

            if (verdict.status() == ProductStatus.DOUBTFUL) {
                // still doubtful by the rules: refresh why, unless a reviewer set the verdict
                if (oldStatus == ProductStatus.DOUBTFUL) {
                    product.setVerdictReason(verdict.reason());
                    product.setFlaggedIngredients(verdict.flaggedIngredients());
                }
                product.setReVerifying(true);
                log.info("Re-verifying (still doubtful): {}", product.getName());
            } else {
                product.setStatus(verdict.status());
                product.setVerdictReason(verdict.reason());
                product.setFlaggedIngredients(verdict.flaggedIngredients());
                product.setReVerifying(false);
                log.info("Re-verified {} -> {}", product.getName(), verdict.status());
            }

            product.setExpiresAt(LocalDateTime.now().plusMonths(2));
            productRepository.save(product);

            // a rules change can flip a verdict; record it and tell everyone waiting, like an override does
            if (product.getStatus() != oldStatus) {
                VerdictHistory history = new VerdictHistory();
                history.setProduct(product);
                history.setPreviousStatus(oldStatus);
                history.setNewStatus(product.getStatus());
                history.setChangedBy(null); // automated re-check
                verdictHistoryRepository.save(history);

                verdictService.notifyWaitlist(product, product.getStatus());
            }
        }
    }

    /**
     * Alerts admins about products where we emailed the manufacturer 7+ days ago
     * and have no reply since that email. Dedupes by skipping products that already have an
     * admin-alert recorded (EmailType.ADMIN_ALERT).
     */
    @Scheduled(cron = "0 0 9 * * *")
    public void alertAdminsForNoReply() {
        LocalDateTime sevenDaysAgo = LocalDateTime.now().minusDays(7);

        List<ManufacturerEmail> oldOutgoing =
                manufacturerEmailRepository.findByEmailTypeAndSentAtBefore(EmailType.OUTGOING, sevenDaysAgo);

        for (ManufacturerEmail outgoing : oldOutgoing) {
            Product product = outgoing.getProduct();

            // only a reply to this email counts; an older reply doesn't answer a re-ask
            boolean hasReply = manufacturerEmailRepository
                    .existsByProductAndEmailTypeAndReceivedAtAfter(product, EmailType.INCOMING, outgoing.getSentAt());
            boolean alreadyAlerted = manufacturerEmailRepository
                    .existsByProductAndEmailType(product, EmailType.ADMIN_ALERT);

            if (!hasReply && !alreadyAlerted && product.getStatus() == ProductStatus.DOUBTFUL) {
                emailService.sendEmail(
                        adminAlertEmail,
                        "No reply from manufacturer: " + product.getName(),
                        "The manufacturer of " + product.getName() + " (" + product.getManufacturerEmail()
                                + ") has not replied to our halal inquiry after 7 days. Please follow up."
                );

                ManufacturerEmail alert = new ManufacturerEmail();
                alert.setProduct(product);
                alert.setEmailType(EmailType.ADMIN_ALERT);
                alert.setSubject("Admin alert: no manufacturer reply");
                alert.setBody("Alerted admins about no reply for " + product.getName());
                alert.setSentAt(LocalDateTime.now());
                manufacturerEmailRepository.save(alert);

                log.info("Admin alerted for no reply: {}", product.getName());
            }
        }
    }
}