package com.halalsnap.halalsnap_backend.service;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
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

    public String extractUsername(String token) {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);

            JWKSet jwkSet = JWKSet.load(new URL(jwksUrl));
            ECKey ecKey = (ECKey) jwkSet.getKeyByKeyId(signedJWT.getHeader().getKeyID());
            if (ecKey == null) {
                throw new RuntimeException("No matching key found in JWKS");
            }

            JWSVerifier verifier = new ECDSAVerifier(ecKey.toECPublicKey());
            if (!signedJWT.verify(verifier)) {
                throw new RuntimeException("Invalid token signature");
            }

            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();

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
            SignedJWT signedJWT = SignedJWT.parse(token);
            Boolean verified = signedJWT.getJWTClaimsSet().getBooleanClaim("email_verified");
            return Boolean.TRUE.equals(verified);
        } catch (Exception e) {
            return false;
        }
    }
}