package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ManufacturerEmailRepository extends JpaRepository<ManufacturerEmail, Long> {
    boolean existsByProductAndEmailType(Product product, EmailType emailType);
}