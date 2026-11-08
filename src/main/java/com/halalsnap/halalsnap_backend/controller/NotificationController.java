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
    public ResponseEntity<String> register(@RequestBody RegisterDeviceRequest request) {
        if (request == null || request.fid() == null || request.fid().isBlank()) {
            throw new BadRequestException("fid is required");
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        AppUser user = appUserRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String fid = request.fid().trim();

        // same device may log into a different account; move the FID to the current user
        DeviceToken deviceToken = deviceTokenRepository.findByFid(fid)
                .orElseGet(DeviceToken::new);
        deviceToken.setFid(fid);
        deviceToken.setUser(user);
        deviceTokenRepository.save(deviceToken);

        return ResponseEntity.ok("Device registered");
    }

    /**
     * Call on logout so this device stops getting the account's pushes. Only removes the FID if
     * it belongs to the caller; succeeds either way so the app can call it blindly.
     */
    @PostMapping("/unregister")
    public ResponseEntity<String> unregister(@RequestBody RegisterDeviceRequest request) {
        if (request == null || request.fid() == null || request.fid().isBlank()) {
            throw new BadRequestException("fid is required");
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        deviceTokenRepository.findByFid(request.fid().trim())
                .filter(deviceToken -> deviceToken.getUser() != null && email.equals(deviceToken.getUser().getEmail()))
                .ifPresent(deviceTokenRepository::delete);

        return ResponseEntity.ok("Device unregistered");
    }

    /** fid = the app's Firebase Installation ID (FCM registration tokens are deprecated). */
    public record RegisterDeviceRequest(String fid) {}
}