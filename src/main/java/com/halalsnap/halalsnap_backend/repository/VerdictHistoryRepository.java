package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.VerdictHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VerdictHistoryRepository extends JpaRepository<VerdictHistory, Long> {
    List<VerdictHistory> findByProductOrderByChangedAtDesc(Product product);
    List<VerdictHistory> findByChangedBy(AppUser user);
}