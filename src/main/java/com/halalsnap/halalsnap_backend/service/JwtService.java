package com.halalsnap.halalsnap_backend.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.RemoteJWKSet;
import com.nimbusds.jose.proc.JWSKeySelector;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.ConfigurableJWTProcessor;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.util.Date;

@Service
public class JwtService {

    @Value("${supabase.jwks.url}")
    private String jwksUrl;

    @Value("${supabase.jwt.issuer}")
    private String expectedIssuer;

    @Value("${supabase.jwt.audience}")
    private String expectedAudience;

    // JWT processor with a cached, auto-refreshing JWKS source (built once at startup)
    private ConfigurableJWTProcessor<SecurityContext> jwtProcessor;

    @PostConstruct
    public void init() throws Exception {
        JWKSource<SecurityContext> keySource = new RemoteJWKSet<>(new URL(jwksUrl));
        JWSKeySelector<SecurityContext> keySelector =
                new JWSVerificationKeySelector<>(JWSAlgorithm.ES256, keySource);

        ConfigurableJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
        processor.setJWSKeySelector(keySelector);
        this.jwtProcessor = processor;
    }

    public String extractUsername(String token) {
        try {
            // verifies signature against the cached JWKS (no network call per request)
            JWTClaimsSet claims = jwtProcessor.process(token, null);

            // issuer check — must be from our Supabase project
            if (!expectedIssuer.equals(claims.getIssuer())) {
                throw new RuntimeException("Invalid token issuer");
            }

            // audience check — must be intended for our app
            if (claims.getAudience() == null || !claims.getAudience().contains(expectedAudience)) {
                throw new RuntimeException("Invalid token audience");
            }

            // expiry check
            Date expiration = claims.getExpirationTime();
            if (expiration == null || expiration.before(new Date())) {
                throw new RuntimeException("Token expired");
            }

            return claims.getStringClaim("email");
        } catch (Exception e) {
            throw new RuntimeException("Token verification failed: " + e.getMessage());
        }
    }

    public boolean isTokenValid(String token, String username) {
        try {
            return extractUsername(token).equals(username);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isEmailVerified(String token) {
        try {
            com.nimbusds.jwt.SignedJWT signedJWT = com.nimbusds.jwt.SignedJWT.parse(token);
            Boolean verified = signedJWT.getJWTClaimsSet().getBooleanClaim("email_verified");
            return Boolean.TRUE.equals(verified);
        } catch (Exception e) {
            return false;
        }
    }
}