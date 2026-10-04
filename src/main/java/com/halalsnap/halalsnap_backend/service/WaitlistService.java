package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.exception.BadRequestException;
import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.Waitlist;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import com.halalsnap.halalsnap_backend.repository.WaitlistRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class WaitlistService {
    private final WaitlistRepository waitlistRepository;
    private final ProductRepository productRepository;
    private final AppUserRepository appUserRepository;

    public WaitlistService(WaitlistRepository waitlistRepository, ProductRepository productRepository, AppUserRepository appUserRepository) {
        this.waitlistRepository = waitlistRepository;
        this.productRepository = productRepository;
        this.appUserRepository = appUserRepository;
    }

    public void joinWaitlist(Long productId, String email) {
        Optional<Product> product = productRepository.findById(productId);
        Optional<AppUser> user = appUserRepository.findByEmail(email);
        if (!product.isPresent()) {
            throw new ResourceNotFoundException("Product not found");
        }
        if (!user.isPresent()) {
            throw new ResourceNotFoundException("User not found");
        }
        if (!(product.get().getStatus() == ProductStatus.DOUBTFUL)) {
            throw new BadRequestException("Product is not in doubtful status");
        }
        if (waitlistRepository.existsByProductAndUser(product.get(), user.get())) {
            throw new BadRequestException("User already in waitlist");
        }
        Waitlist waitlist = new Waitlist();
        waitlist.setProduct(product.get());
        waitlist.setUser(user.get());
        waitlistRepository.save(waitlist);
    }
}