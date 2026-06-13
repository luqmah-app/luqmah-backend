package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.service.WaitlistService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/waitlist")
public class WaitlistController {
    private final WaitlistService waitlistService;

    public WaitlistController(WaitlistService waitlistService) {
        this.waitlistService = waitlistService;
    }

    @PostMapping("/join/{productId}")
    public ResponseEntity<String> join(@PathVariable Long productId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        waitlistService.joinWaitlist(productId, email);
        return ResponseEntity.ok("Successfully joined the waitlist");
    }
}
