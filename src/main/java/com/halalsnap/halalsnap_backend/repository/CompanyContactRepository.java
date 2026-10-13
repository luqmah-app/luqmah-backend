package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.CompanyContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyContactRepository extends JpaRepository<CompanyContact, Long> {
    Optional<CompanyContact> findByCompanyNameAndMarket(String companyName, String market);

    List<CompanyContact> findAllByOrderByCompanyNameAsc();
}