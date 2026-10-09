package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AppUserRepository appUserRepository;
    private final JwtService jwtService;

    public AuthService(AppUserRepository appUserRepository, JwtService jwtService) {
        this.appUserRepository = appUserRepository;
        this.jwtService = jwtService;
    }

    public AppUser getOrCreateUser(String token) {
        String email = jwtService.extractUsername(token);
        log.info("Syncing user: {}", email);
        return appUserRepository.findByEmail(email).orElseGet(() -> {
            log.info("Creating new user: {}", email);
            AppUser newUser = new AppUser();
            newUser.setEmail(email);
            newUser.setPassword("supabase-managed");
            newUser.setRole(UserRole.USER);
            return appUserRepository.save(newUser);
        });
    }
}