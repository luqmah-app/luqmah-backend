package com.halalsnap.halalsnap_backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InboundEmailServiceTest {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String WEBHOOK_SECRET =
            "whsec_" + Base64.getEncoder().encodeToString("test-signing-secret".getBytes(StandardCharsets.UTF_8));

    private InboundEmailService service;
    private ManufacturerEmailRepository emailRepository;

    private static String now() {
        return String.valueOf(System.currentTimeMillis() / 1000);
    }

    @BeforeEach
    void setUp() {
        emailRepository = mock(ManufacturerEmailRepository.class);
        service = new InboundEmailService(null, emailRepository);
        ReflectionTestUtils.setField(service, "webhookSecret", WEBHOOK_SECRET);
    }

    @Test
    void verifySignature_acceptsCorrectlySignedRequest() throws Exception {
        String rawBody = "{\"type\":\"email.received\"}";
        String svixId = "msg_123";
        String svixTimestamp = now();
        String signature = "v1," + computeSignature(svixId, svixTimestamp, rawBody);

        assertDoesNotThrow(() -> service.verifySignature(rawBody, svixId, svixTimestamp, signature));
    }

    @Test
    void verifySignature_rejectsCorrectlySignedButOldRequest() throws Exception {
        String rawBody = "{\"type\":\"email.received\"}";
        String oldTimestamp = String.valueOf(System.currentTimeMillis() / 1000 - 600);
        String signature = "v1," + computeSignature("msg_123", oldTimestamp, rawBody);

        assertThrows(SecurityException.class,
                () -> service.verifySignature(rawBody, "msg_123", oldTimestamp, signature));
    }

    @Test
    void processWebhook_alreadyRecordedReply_isSkippedWithoutFetching() {
        when(emailRepository.existsByResendEmailId("email_1")).thenReturn(true);

        // no Resend URL is set, so a fetch would fail; returning true proves it was skipped
        assertTrue(service.processWebhook("{\"type\":\"email.received\",\"data\":{\"email_id\":\"email_1\"}}"));
        verify(emailRepository, never()).save(any());
    }

    @Test
    void verifySignature_rejectsTamperedSignature() {
        String rawBody = "{\"type\":\"email.received\"}";
        String svixId = "msg_123";
        String svixTimestamp = now();
        String tamperedSignature = "v1,bm90LXRoZS1yZWFsLXNpZ25hdHVyZQ==";

        assertThrows(SecurityException.class,
                () -> service.verifySignature(rawBody, svixId, svixTimestamp, tamperedSignature));
    }

    @Test
    void verifySignature_rejectsSignatureComputedForADifferentBody() throws Exception {
        String svixId = "msg_123";
        String svixTimestamp = now();
        String signatureForOriginalBody = "v1," + computeSignature(svixId, svixTimestamp, "{\"original\":true}");

        assertThrows(SecurityException.class,
                () -> service.verifySignature("{\"tampered\":true}", svixId, svixTimestamp, signatureForOriginalBody));
    }

    @Test
    void verifySignature_rejectsMissingSvixId() {
        assertThrows(SecurityException.class,
                () -> service.verifySignature("{}", null, now(), "v1,abc"));
    }

    @Test
    void verifySignature_rejectsMissingSvixTimestamp() {
        assertThrows(SecurityException.class,
                () -> service.verifySignature("{}", "msg_123", null, "v1,abc"));
    }

    @Test
    void verifySignature_rejectsMissingSvixSignature() {
        assertThrows(SecurityException.class,
                () -> service.verifySignature("{}", "msg_123", now(), null));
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
