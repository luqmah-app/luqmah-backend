package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.exception.BadRequestException;
import com.halalsnap.halalsnap_backend.exception.ResourceNotFoundException;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.DeviceToken;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.DeviceTokenRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final DeviceTokenRepository deviceTokenRepository;
    private final AppUserRepository appUserRepository;

    public NotificationController(DeviceTokenRepository deviceTokenRepository,
                                  AppUserRepository appUserRepository) {
        this.deviceTokenRepository = deviceTokenRepository;
        this.appUserRepository = appUserRepository;
    }

    @PostMapping("/register")
    public ResponseEntity<String> register(@RequestBody RegisterTokenRequest request) {
        if (request == null || request.token() == null || request.token().isBlank()) {
            throw new BadRequestException("Device token is required");
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String token = request.token().trim();

        // same device may log into a different account; move the token to the current user
        DeviceToken deviceToken = deviceTokenRepository.findByToken(token)
                .orElseGet(DeviceToken::new);
        deviceToken.setToken(token);
        deviceToken.setUser(user);
        deviceTokenRepository.save(deviceToken);

        return ResponseEntity.ok("Device token registered");
    }

    /**
     * Call on logout so this device stops getting the account's pushes. Only removes the token if
     * it belongs to the caller; succeeds either way so the app can call it blindly.
     */
    @PostMapping("/unregister")
    public ResponseEntity<String> unregister(@RequestBody RegisterTokenRequest request) {
        if (request == null || request.token() == null || request.token().isBlank()) {
            throw new BadRequestException("Device token is required");
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        deviceTokenRepository.findByToken(request.token().trim())
                .filter(deviceToken -> deviceToken.getUser() != null && email.equals(deviceToken.getUser().getEmail()))
                .ifPresent(deviceTokenRepository::delete);

        return ResponseEntity.ok("Device token unregistered");
    }

    public record RegisterTokenRequest(String token) {}
}