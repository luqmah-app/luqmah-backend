package com.halalsnap.halalsnap_backend.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halalsnap.halalsnap_backend.dto.ResendReceivedEmail;
import com.halalsnap.halalsnap_backend.dto.ResendWebhookEvent;
import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.model.ReviewStatus;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class InboundEmailService {

    private static final Logger log = LoggerFactory.getLogger(InboundEmailService.class);

    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile("product-(\\d+)@");
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long MAX_WEBHOOK_AGE_SECONDS = 5 * 60;

    @Value("${RESEND_API_KEY}")
    private String resendApiKey;

    @Value("${RESEND_WEBHOOK_SECRET}")
    private String webhookSecret;

    @Value("${resend.api.url}")
    private String resendApiUrl;

    @Value("${ai.service.url}")
    private String aiServiceUrl;

    // shared secret the AI service requires; the same value is set on the backend and the AI service
    @Value("${AI_SERVICE_KEY:}")
    private String aiServiceKey;

    private final ProductRepository productRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final RestClient restClient = RestClient.create();

    public InboundEmailService(ProductRepository productRepository,
                               ManufacturerEmailRepository manufacturerEmailRepository) {
        this.productRepository = productRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
    }

    public void verifySignature(String rawBody, String svixId, String svixTimestamp, String svixSignature) {
        if (svixId == null || svixTimestamp == null || svixSignature == null) {
            throw new SecurityException("Missing Svix signature headers");
        }

        // reject old requests so a captured webhook can't be replayed later
        try {
            long sentAt = Long.parseLong(svixTimestamp.trim());
            if (Math.abs(System.currentTimeMillis() / 1000 - sentAt) > MAX_WEBHOOK_AGE_SECONDS) {
                throw new SecurityException("Webhook timestamp too old");
            }
        } catch (NumberFormatException e) {
            throw new SecurityException("Invalid Svix timestamp");
        }

        String expected = sign(svixId + "." + svixTimestamp + "." + rawBody);

        for (String candidate : svixSignature.split(" ")) {
            String[] parts = candidate.split(",", 2);
            if (parts.length == 2 && constantTimeEquals(parts[1], expected)) {
                return;
            }
        }

        throw new SecurityException("Webhook signature verification failed");
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private String sign(String signedContent) {
        try {
            String secretPart = webhookSecret.startsWith("whsec_") ? webhookSecret.substring(6) : webhookSecret;
            byte[] secretBytes = Base64.getDecoder().decode(secretPart);
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(signedContent.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Could not compute webhook signature", e);
        }
    }

    public boolean processWebhook(String rawBody) {
        ResendWebhookEvent event;
        try {
            event = objectMapper.readValue(rawBody, ResendWebhookEvent.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed webhook payload");
        }

        if (!"email.received".equals(event.getType())) {
            return false;
        }

        if (event.getData() == null || event.getData().getEmailId() == null) {
            throw new IllegalArgumentException("Missing email_id in webhook payload");
        }

        String emailId = event.getData().getEmailId();
        if (manufacturerEmailRepository.existsByResendEmailId(emailId)) {
            log.info("Reply {} already recorded; ignoring repeated webhook", emailId);
            return true;
        }

        ResendReceivedEmail email = fetchReceivedEmail(emailId);
        ManufacturerEmail reply = recordReply(email, emailId);
        suggestVerdict(reply);
        return true;
    }

    private ResendReceivedEmail fetchReceivedEmail(String emailId) {
        return restClient.get()
                .uri(resendApiUrl + "/emails/receiving/" + emailId)
                .header("Authorization", "Bearer " + resendApiKey)
                .retrieve()
                .body(ResendReceivedEmail.class);
    }

    private ManufacturerEmail recordReply(ResendReceivedEmail email, String resendEmailId) {
        Long productId = extractProductId(email == null ? null : email.getTo());

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("No product found for id " + productId));

        ManufacturerEmail reply = new ManufacturerEmail();
        reply.setProduct(product);
        reply.setEmailType(EmailType.INCOMING);
        reply.setSubject(email.getSubject());
        reply.setBody(email.getText());
        reply.setReceivedAt(LocalDateTime.now());
        reply.setResendEmailId(resendEmailId);
        // every reply waits for an ADMIN or SCHOLAR, even if the AI can't read it
        reply.setReviewStatus(ReviewStatus.PENDING);

        return manufacturerEmailRepository.save(reply);
    }

    /**
     * Asks the AI for a suggested verdict and stores it on the reply. The product is not changed
     * here; a reviewer applies the verdict (see VerdictService.approveReply).
     */
    private void suggestVerdict(ManufacturerEmail reply) {
        Product product = reply.getProduct();
        String replyBody = reply.getBody();
        if (replyBody == null || replyBody.isBlank()) {
            log.warn("Inbound reply had no body text; no AI suggestion for product {}", product.getId());
            return;
        }

        try {
            AiReplyResponse analysis = restClient.post()
                    .uri(aiServiceUrl + "/parse-reply")
                    .header("X-Service-Key", aiServiceKey)
                    .body(Map.of(
                            "email_body", replyBody,
                            "product_name", product.getName() == null ? "" : product.getName(),
                            // so the AI only suggests HALAL when every flagged ingredient is cleared
                            "flagged_ingredients", product.getFlaggedIngredients() == null
                                    ? List.of() : List.copyOf(product.getFlaggedIngredients())
                    ))
                    .retrieve()
                    .body(AiReplyResponse.class);

            if (analysis != null && analysis.verdict() != null) {
                reply.setSuggestedStatus(ProductStatus.valueOf(analysis.verdict()));
                reply.setSuggestedReason(analysis.reason());
                manufacturerEmailRepository.save(reply);
            }
        } catch (Exception e) {
            log.error("Could not parse manufacturer reply for product {}: {}", product.getId(), e.getMessage());
        }
    }

    private Long extractProductId(List<String> toAddresses) {
        if (toAddresses == null) {
            throw new IllegalArgumentException("Missing 'to' addresses on received email");
        }

        for (String to : toAddresses) {
            Matcher matcher = PRODUCT_ID_PATTERN.matcher(to);
            if (matcher.find()) {
                return Long.parseLong(matcher.group(1));
            }
        }

        throw new IllegalArgumentException("No product id found in 'to' addresses: " + toAddresses);
    }

    private record AiReplyResponse(String verdict, String reason) {}
}