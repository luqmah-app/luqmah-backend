package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.exception.BadRequestException;
import com.halalsnap.halalsnap_backend.service.JwtService;
import com.halalsnap.halalsnap_backend.service.WaitlistService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/waitlist")
public class WaitlistController {
    private final WaitlistService waitlistService;
    private final JwtService jwtService;

    public WaitlistController(WaitlistService waitlistService, JwtService jwtService) {
        this.waitlistService = waitlistService;
        this.jwtService = jwtService;
    }

    @PostMapping("/join/{productId}")
    public ResponseEntity<String> join(@PathVariable Long productId,
                                       @RequestHeader("Authorization") String authHeader) {
        String token = authHeader.substring(7);
        if (!jwtService.isEmailVerified(token)) {
            throw new BadRequestException("Please verify your email before joining the waitlist");
        }
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        waitlistService.joinWaitlist(productId, email);
        return ResponseEntity.ok("Successfully joined the waitlist");
    }
}