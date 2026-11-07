package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.VerdictHistory;
import com.halalsnap.halalsnap_backend.service.VerdictService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
            @RequestParam ProductStatus newStatus,
            @RequestParam(required = false) String reason) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        verdictService.overrideVerdict(productId, newStatus, reason, email);
        return ResponseEntity.ok("Verdict updated successfully");
    }

    @GetMapping("/history/{productId}")
    public ResponseEntity<List<VerdictHistory>> getHistory(@PathVariable Long productId) {
        return ResponseEntity.ok(verdictService.getHistory(productId));
    }
}