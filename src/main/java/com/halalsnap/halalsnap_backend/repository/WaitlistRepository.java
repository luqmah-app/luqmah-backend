package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.Waitlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WaitlistRepository extends JpaRepository<Waitlist, Long> {

    List<Waitlist> findAllByProduct(Product product);

    Boolean existsByProductAndUser(Product product, AppUser user);
    List<Waitlist> findByUser(AppUser user);

}
