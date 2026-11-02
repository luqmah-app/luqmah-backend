package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ManufacturerEmailRepository extends JpaRepository<ManufacturerEmail, Long> {
    boolean existsByProductAndEmailType(Product product, EmailType emailType);

    // a reply received after a given time, so an old reply doesn't count for a newer email
    boolean existsByProductAndEmailTypeAndReceivedAtAfter(Product product, EmailType emailType, LocalDateTime after);

    // outgoing emails sent before a cutoff, for the no-reply alert
    List<ManufacturerEmail> findByEmailTypeAndSentAtBefore(EmailType emailType, LocalDateTime cutoff);

    // all emails of one type, oldest first, for the admin no-reply list
    List<ManufacturerEmail> findByEmailTypeOrderBySentAtAsc(EmailType emailType);

    // one product's emails of one type, for resends
    List<ManufacturerEmail> findByProductAndEmailType(Product product, EmailType emailType);

    // replies waiting for human review, oldest first
    List<ManufacturerEmail> findByEmailTypeAndReviewStatusOrderByReceivedAtAsc(EmailType emailType, ReviewStatus reviewStatus);
}