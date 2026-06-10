package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.VerdictHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerdictHistoryRepository extends JpaRepository<VerdictHistory, Long> {
}
