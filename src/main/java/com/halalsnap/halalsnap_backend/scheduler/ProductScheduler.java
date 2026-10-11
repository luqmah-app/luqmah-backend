package com.halalsnap.halalsnap_backend.scheduler;

import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class ProductScheduler {

    private static final Logger log = LoggerFactory.getLogger(ProductScheduler.class);

    private final ProductRepository productRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final EmailService emailService;

    public ProductScheduler(ProductRepository productRepository,
                            ManufacturerEmailRepository manufacturerEmailRepository,
                            EmailService emailService) {
        this.productRepository = productRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.emailService = emailService;
    }

    @Scheduled(cron = "0 0 0 * * *")
    public void checkExpiredProducts() {
        List<Product> expiredProducts = productRepository
                .findByExpiresAtBeforeAndStatusNot(LocalDateTime.now(), ProductStatus.UNKNOWN);

        for (Product product : expiredProducts) {
            product.setStatus(ProductStatus.UNKNOWN);
            productRepository.save(product);
            log.info("Reset expired product: {}", product.getName());
        }
    }

    /**
     * Alerts admins about products where we emailed the manufacturer 7+ days ago
     * and still have no reply. Dedupes by skipping products that already have an
     * admin-alert recorded (EmailType.ADMIN_ALERT).
     */
    @Scheduled(cron = "0 0 9 * * *")
    public void alertAdminsForNoReply() {
        LocalDateTime sevenDaysAgo = LocalDateTime.now().minusDays(7);

        List<ManufacturerEmail> oldOutgoing =
                manufacturerEmailRepository.findByEmailTypeAndSentAtBefore(EmailType.OUTGOING, sevenDaysAgo);

        for (ManufacturerEmail outgoing : oldOutgoing) {
            Product product = outgoing.getProduct();

            boolean hasReply = manufacturerEmailRepository
                    .existsByProductAndEmailType(product, EmailType.INCOMING);
            boolean alreadyAlerted = manufacturerEmailRepository
                    .existsByProductAndEmailType(product, EmailType.ADMIN_ALERT);

            if (!hasReply && !alreadyAlerted && product.getStatus() == ProductStatus.DOUBTFUL) {
                emailService.sendEmail(
                        System.getenv("RESEND_FROM_EMAIL"),
                        "No reply from manufacturer: " + product.getName(),
                        "The manufacturer of " + product.getName() + " (" + product.getManufacturerEmail()
                                + ") has not replied to our halal inquiry after 7 days. Please follow up."
                );

                // record the alert so we don't send it again tomorrow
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