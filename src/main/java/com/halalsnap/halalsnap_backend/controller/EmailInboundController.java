package com.halalsnap.halalsnap_backend.controller;

import com.halalsnap.halalsnap_backend.service.InboundEmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

@RestController
@RequestMapping("/api/emails")
public class EmailInboundController {

    private static final Logger log = LoggerFactory.getLogger(EmailInboundController.class);

    private final InboundEmailService inboundEmailService;

    public EmailInboundController(InboundEmailService inboundEmailService) {
        this.inboundEmailService = inboundEmailService;
    }

    @PostMapping(value = "/inbound", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> handleInbound(
            @RequestHeader(value = "svix-id", required = false) String svixId,
            @RequestHeader(value = "svix-timestamp", required = false) String svixTimestamp,
            @RequestHeader(value = "svix-signature", required = false) String svixSignature,
            @RequestBody String rawBody) {
        try {
            inboundEmailService.verifySignature(rawBody, svixId, svixTimestamp, svixSignature);
            boolean recorded = inboundEmailService.processWebhook(rawBody);
            return ResponseEntity.ok(recorded ? "Reply recorded" : "Event ignored (not email.received)");
        } catch (SecurityException e) {
            log.error("Rejected inbound webhook (bad signature): {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            log.error("Rejected inbound webhook (bad payload): {}", e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (RestClientException e) {
            log.error("Could not fetch received email from Resend: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("Could not reach Resend to fetch email content");
        } catch (Exception e) {
            log.error("Unexpected error handling inbound webhook: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal error processing webhook");
        }
    }
}