package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ManufacturerEmailRepository extends JpaRepository<ManufacturerEmail, Long> {
    boolean existsByProductAndEmailType(Product product, EmailType emailType);

    // outgoing emails sent before a cutoff — products awaiting a reply
    List<ManufacturerEmail> findByEmailTypeAndSentAtBefore(EmailType emailType, LocalDateTime cutoff);
}