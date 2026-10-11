package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AppUserRepository appUserRepository;

    public AdminController(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @PatchMapping("/users/{email}/role")
    public ResponseEntity<Map<String, String>> updateRole(
            @PathVariable String email,
            @RequestParam UserRole role) {

        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        user.setRole(role);
        appUserRepository.save(user);

        return ResponseEntity.ok(Map.of(
                "email", user.getEmail(),
                "role", user.getRole().name()
        ));
    }
}