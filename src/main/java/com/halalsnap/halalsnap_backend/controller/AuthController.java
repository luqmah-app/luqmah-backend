package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.dto.AuthRequest;
import com.halalsnap.halalsnap_backend.dto.AuthResponse;
import com.halalsnap.halalsnap_backend.service.AuthService;
import com.halalsnap.halalsnap_backend.service.JwtService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, JwtService jwtService) {
        this.authService = authService;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, String>> me(@RequestHeader("Authorization") String authHeader) {
        String token = authHeader.substring(7);
        String email = jwtService.extractUsername(token);
        String role = jwtService.extractRole(token);
        return ResponseEntity.ok(Map.of("email", email, "role", role));
    }
}