package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ScanHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScanHistoryRepository extends JpaRepository<ScanHistory, Long> {
    Page<ScanHistory> findByUserOrderByScannedAtDesc(AppUser user, Pageable pageable);
    boolean existsByUserAndProduct(AppUser user, Product product);
    List<ScanHistory> findByUser(AppUser user);
}