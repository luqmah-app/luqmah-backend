package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.ManufacturerContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ManufacturerContactRepository extends JpaRepository<ManufacturerContact, Long> {
    Optional<ManufacturerContact> findByCompanyName(String companyName);
}