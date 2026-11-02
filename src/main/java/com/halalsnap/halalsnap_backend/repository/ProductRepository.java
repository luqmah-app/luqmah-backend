package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByBarcode(String barcode);

    List<Product> findByExpiresAtBeforeAndStatusNot(LocalDateTime date, ProductStatus status);

    Page<Product> findByNameContainingIgnoreCaseOrCompanyContainingIgnoreCaseOrBarcodeContaining(
            String name, String company, String barcode, Pageable pageable
    );

    // products with a manufacturer email, for the pending-outreach list
    List<Product> findByStatusAndManufacturerEmailIsNotNull(ProductStatus status);

    // products with no manufacturer email, for the missing-contact list
    List<Product> findByStatusAndManufacturerEmailIsNull(ProductStatus status);

}