package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByBarcode(String barcode);

}
