package com.halalsnap.halalsnap_backend.security;

import com.halalsnap.halalsnap_backend.service.JwtService;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    // general per-minute abuse brake (all requests, per IP)
    private final Map<String, Bucket> rateBuckets = new ConcurrentHashMap<>();
    // daily scan cap for guests (per device-id only)
    private final Map<String, Bucket> guestScanBuckets = new ConcurrentHashMap<>();

    private static final int GUEST_SCANS_PER_DAY = 10;

    private final JwtService jwtService;

    public RateLimitFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    private Bucket createRateBucket() {
        Bandwidth limit = Bandwidth.classic(30, Refill.greedy(30, Duration.ofMinutes(1)));
        return Bucket.builder().addLimit(limit).build();
    }

    private Bucket createGuestScanBucket() {
        Bandwidth limit = Bandwidth.classic(
                GUEST_SCANS_PER_DAY,
                Refill.greedy(GUEST_SCANS_PER_DAY, Duration.ofDays(1))
        );
        return Bucket.builder().addLimit(limit).build();
    }

    private Bucket getRateBucket(String ip) {
        return rateBuckets.computeIfAbsent(ip, k -> createRateBucket());
    }

    private Bucket getGuestScanBucket(String deviceId) {
        return guestScanBuckets.computeIfAbsent(deviceId, k -> createGuestScanBucket());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String ip = clientIp(request);

        // 1. general per-minute brake on everything
        Bucket rateBucket = getRateBucket(ip);
        if (!rateBucket.tryConsume(1)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.getWriter().write("Too many requests - please slow down");
            return;
        }

        // 2. daily scan cap for guests (no Authorization header) on the scan endpoint
        if (isGuestScan(request)) {
            String deviceId = request.getHeader("X-Device-Id");
            if (deviceId == null || deviceId.isBlank()) {
                response.setStatus(HttpStatus.BAD_REQUEST.value());
                response.getWriter().write("X-Device-Id header required");
                return;
            }
            Bucket scanBucket = getGuestScanBucket(deviceId.trim());
            if (!scanBucket.tryConsume(1)) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.getWriter().write(
                        "Daily scan limit reached. Sign in for unlimited scans.");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Real client IP. Behind a proxy (Caddy on the server), getRemoteAddr() is the proxy,
     * so use the first IP in X-Forwarded-For when present.
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /** A guest scan = a request to the scan endpoint without a valid login token. */
    private boolean isGuestScan(HttpServletRequest request) {
        String path = request.getRequestURI();
        boolean isScan = path != null && path.startsWith("/api/products/scan/");
        return isScan && !hasValidToken(request);
    }

    // a made-up "Authorization" header must not skip the guest limit
    private boolean hasValidToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return false;
        }
        try {
            return jwtService.extractUsername(authHeader.substring(7)) != null;
        } catch (Exception e) {
            return false;
        }
    }

    // shortcut: maps are cleared daily instead of expiring per key, so the guest limit is
    // "10 per calendar day" (server time); switch to an expiring cache if traffic grows a lot
    @Scheduled(cron = "0 0 0 * * *")
    public void clearBuckets() {
        rateBuckets.clear();
        guestScanBuckets.clear();
    }
}
