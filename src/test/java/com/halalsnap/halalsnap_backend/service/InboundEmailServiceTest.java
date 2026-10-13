package com.halalsnap.halalsnap_backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InboundEmailServiceTest {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String WEBHOOK_SECRET =
            "whsec_" + Base64.getEncoder().encodeToString("test-signing-secret".getBytes(StandardCharsets.UTF_8));

    private InboundEmailService service;

    @BeforeEach
    void setUp() {
        service = new InboundEmailService(null, null, null, null);
        ReflectionTestUtils.setField(service, "webhookSecret", WEBHOOK_SECRET);
    }

    @Test
    void verifySignature_acceptsCorrectlySignedRequest() throws Exception {
        String rawBody = "{\"type\":\"email.received\"}";
        String svixId = "msg_123";
        String svixTimestamp = "1690000000";
        String signature = "v1," + computeSignature(svixId, svixTimestamp, rawBody);

        assertDoesNotThrow(() -> service.verifySignature(rawBody, svixId, svixTimestamp, signature));
    }

    @Test
    void verifySignature_rejectsTamperedSignature() {
        String rawBody = "{\"type\":\"email.received\"}";
        String svixId = "msg_123";
        String svixTimestamp = "1690000000";
        String tamperedSignature = "v1,bm90LXRoZS1yZWFsLXNpZ25hdHVyZQ==";

        assertThrows(SecurityException.class,
                () -> service.verifySignature(rawBody, svixId, svixTimestamp, tamperedSignature));
    }

    @Test
    void verifySignature_rejectsSignatureComputedForADifferentBody() throws Exception {
        String svixId = "msg_123";
        String svixTimestamp = "1690000000";
        String signatureForOriginalBody = "v1," + computeSignature(svixId, svixTimestamp, "{\"original\":true}");

        assertThrows(SecurityException.class,
                () -> service.verifySignature("{\"tampered\":true}", svixId, svixTimestamp, signatureForOriginalBody));
    }

    @Test
    void verifySignature_rejectsMissingSvixId() {
        assertThrows(SecurityException.class,
                () -> service.verifySignature("{}", null, "1690000000", "v1,abc"));
    }

    @Test
    void verifySignature_rejectsMissingSvixTimestamp() {
        assertThrows(SecurityException.class,
                () -> service.verifySignature("{}", "msg_123", null, "v1,abc"));
    }

    @Test
    void verifySignature_rejectsMissingSvixSignature() {
        assertThrows(SecurityException.class,
                () -> service.verifySignature("{}", "msg_123", "1690000000", null));
    }

    private String computeSignature(String svixId, String svixTimestamp, String rawBody) throws Exception {
        String secretPart = WEBHOOK_SECRET.substring("whsec_".length());
        byte[] secretBytes = Base64.getDecoder().decode(secretPart);
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
        byte[] hash = mac.doFinal((svixId + "." + svixTimestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(hash);
    }
}
