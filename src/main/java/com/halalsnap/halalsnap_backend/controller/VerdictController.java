package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.service.VerdictService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/verdict")
public class VerdictController {
    private final VerdictService verdictService;

    public VerdictController(VerdictService verdictService) {
        this.verdictService = verdictService;
    }

    @PostMapping("/override/{productId}")
    public ResponseEntity<String> overrideVerdict(
            @PathVariable Long productId,
            @RequestParam ProductStatus newStatus) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        verdictService.overrideVerdict(productId, newStatus, email);
        return ResponseEntity.ok("Verdict updated successfully");
    }
}