package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.service.AccountService;
import com.halalsnap.halalsnap_backend.service.AuthService;
import com.halalsnap.halalsnap_backend.service.JwtService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AccountService accountService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, AccountService accountService, JwtService jwtService) {
        this.authService = authService;
        this.accountService = accountService;
        this.jwtService = jwtService;
    }

    /** Deletes the caller's account: their data here and their Supabase login. Shoppers only. */
    @DeleteMapping("/account")
    public ResponseEntity<Map<String, String>> deleteAccount(@RequestHeader("Authorization") String authHeader) {
        String token = authHeader.substring(7);
        AppUser user = authService.getOrCreateUser(token);
        accountService.deleteOwnAccount(user, jwtService.extractSubject(token));
        return ResponseEntity.ok(Map.of("status", "deleted"));
    }

    @PostMapping("/sync")
    public ResponseEntity<Map<String, String>> sync(@RequestHeader("Authorization") String authHeader) {
        String token = authHeader.substring(7);
        AppUser user = authService.getOrCreateUser(token);
        return ResponseEntity.ok(Map.of("email", user.getEmail(), "role", user.getRole().name()));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, String>> me(@RequestHeader("Authorization") String authHeader) {
        String token = authHeader.substring(7);
        AppUser user = authService.getOrCreateUser(token);
        return ResponseEntity.ok(Map.of("email", user.getEmail(), "role", user.getRole().name()));
    }
}