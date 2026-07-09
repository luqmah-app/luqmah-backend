package com.halalsnap.halalsnap_backend.service;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.util.Date;

@Service
public class JwtService {

    @Value("${supabase.jwks.url}")
    private String jwksUrl;

    public String extractUsername(String token) {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);
            JWKSet jwkSet = JWKSet.load(new URL(jwksUrl));
            ECKey ecKey = (ECKey) jwkSet.getKeyByKeyId(signedJWT.getHeader().getKeyID());
            JWSVerifier verifier = new ECDSAVerifier(ecKey.toECPublicKey());
            if (!signedJWT.verify(verifier)) {
                throw new RuntimeException("Invalid token signature");
            }
            return signedJWT.getJWTClaimsSet().getStringClaim("email");
        } catch (Exception e) {
            throw new RuntimeException("Token verification failed: " + e.getMessage());
        }
    }

    public String extractRole(String token) {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);
            return signedJWT.getJWTClaimsSet().getStringClaim("role");
        } catch (Exception e) {
            throw new RuntimeException("Could not extract role: " + e.getMessage());
        }
    }

    public boolean isTokenValid(String token, String username) {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);
            Date expiration = signedJWT.getJWTClaimsSet().getExpirationTime();
            return extractUsername(token).equals(username) && expiration.after(new Date());
        } catch (Exception e) {
            return false;
        }
    }
}