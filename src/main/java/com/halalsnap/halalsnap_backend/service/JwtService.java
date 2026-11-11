package com.halalsnap.halalsnap_backend.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.RemoteJWKSet;
import com.nimbusds.jose.proc.JWSKeySelector;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.ConfigurableJWTProcessor;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.util.Date;
import java.util.Map;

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
            return verifiedClaims(token).getStringClaim("email");
        } catch (Exception e) {
            // BadCredentialsException maps to 401 in GlobalExceptionHandler
            throw new BadCredentialsException("Token verification failed: " + e.getMessage());
        }
    }

    /** The Supabase user id (the token's "sub"), needed to delete the Supabase login. */
    public String extractSubject(String token) {
        try {
            return verifiedClaims(token).getSubject();
        } catch (Exception e) {
            throw new BadCredentialsException("Token verification failed: " + e.getMessage());
        }
    }

    private JWTClaimsSet verifiedClaims(String token) throws Exception {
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

        return claims;
    }

    public boolean isEmailVerified(String token) {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);
            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();

            // top-level claim (some tokens)
            Boolean topLevel = claims.getBooleanClaim("email_verified");
            if (Boolean.TRUE.equals(topLevel)) {
                return true;
            }

            // nested in user_metadata (Supabase's usual location)
            Object userMetadata = claims.getClaim("user_metadata");
            if (userMetadata instanceof Map<?, ?> metadata) {
                Object verified = metadata.get("email_verified");
                return Boolean.TRUE.equals(verified);
            }

            return false;
        } catch (Exception e) {
            return false;
        }
    }
}