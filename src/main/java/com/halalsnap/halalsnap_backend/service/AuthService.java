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
        String supabaseId = jwtService.extractSubject(token);
        log.info("Syncing user: {}", email);
        AppUser user = appUserRepository.findByEmail(email).orElseGet(() -> {
            log.info("Creating new user: {}", email);
            AppUser newUser = new AppUser();
            newUser.setEmail(email);
            newUser.setPassword("supabase-managed");
            newUser.setRole(UserRole.USER);
            return newUser;
        });
        // older accounts were created before we stored the Supabase id; fill it in on their next sync
        if (supabaseId != null && !supabaseId.equals(user.getSupabaseId())) {
            user.setSupabaseId(supabaseId);
            return appUserRepository.save(user);
        }
        return user.getId() == null ? appUserRepository.save(user) : user;
    }
}