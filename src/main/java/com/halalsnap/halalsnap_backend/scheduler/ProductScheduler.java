package com.halalsnap.halalsnap_backend.scheduler;

import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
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
    private final EmailService emailService;

    public ProductScheduler(ProductRepository productRepository, EmailService emailService) {
        this.productRepository = productRepository;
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

    @Scheduled(cron = "0 0 9 * * *")
    public void alertAdminsForNoReply() {
        // Find DOUBTFUL products older than 7 days with no verdict change
        List<Product> stuckProducts = productRepository
                .findByExpiresAtBeforeAndStatusNot(
                        LocalDateTime.now().plusMonths(2).minusDays(7),
                        ProductStatus.HALAL
                );

        for (Product product : stuckProducts) {
            if (product.getStatus() == ProductStatus.DOUBTFUL && product.getManufacturerEmail() != null) {
                emailService.sendEmail(
                        System.getenv("RESEND_FROM_EMAIL"),
                        "No reply from manufacturer: " + product.getName(),
                        "The manufacturer of " + product.getName() + " (" + product.getManufacturerEmail() + ") has not replied to our halal inquiry. Please follow up."
                );
                log.info("Admin alerted for no reply: {}", product.getName());
            }
        }
    }
}