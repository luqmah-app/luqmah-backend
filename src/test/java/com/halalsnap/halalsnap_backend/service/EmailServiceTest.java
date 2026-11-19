package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.model.ProductStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class EmailServiceTest {

    private final EmailService emailService = new EmailService();

    @Test
    void outreachEmail_asksTheQuestionsTheRulingNeeds() {
        String body = emailService.buildManufacturerEmail(
                "Gummy Bears", "Candy Co", List.of("Gelatin", "Natural Flavors", "Mono- and Diglycerides"));

        assertTrue(body.contains("1. Gelatin: Is it made from fish, beef (bovine), pork (porcine)"));
        assertTrue(body.contains("2. Natural Flavors: Can you confirm the flavors are not derived from wine or date-derived alcohol"));
        assertTrue(body.contains("contain no animal-derived sources except dairy"));
        assertTrue(body.contains("3. Mono- and Diglycerides: Is it derived from plant, animal, synthetic or microbial sources?"));
        assertTrue(body.contains("4. Is this product certified halal? If so, by which organization"));
    }

    @Test
    void outreachEmail_noFlaggedIngredients_stillAsksSomethingUseful() {
        String body = emailService.buildManufacturerEmail("Gummy Bears", null, List.of());

        assertTrue(body.startsWith("Hello,\n"), "no company name: no \"Dear team team\"");
        assertTrue(body.contains("1. Do any ingredients in this product come from animal sources"));
        assertTrue(body.contains("2. Is this product certified halal?"));
    }

    @Test
    void verdictUpdateHtml_escapesProductNameAndShowsVerdictWord() {
        String html = EmailLayout.verdictUpdate("<script>alert(1)</script> & Co", ProductStatus.HARAM);

        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt; &amp; Co"));
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains(">Haram<"));
        assertTrue(html.contains("support@luqmah.app"));
        assertTrue(EmailLayout.verdictUpdate("x", ProductStatus.UNKNOWN).contains(">Checking<"));
    }

    @Test
    void fromText_escapesExternalData() {
        String html = EmailLayout.fromText("Reviewing <script>x</script>\nnext line\n\nSecond");

        assertTrue(html.contains("Reviewing &lt;script&gt;x&lt;/script&gt;<br>next line</p>"));
        assertTrue(html.contains(">Second</p>"));
        assertFalse(html.contains("<script>"));
    }

    @Test
    void payload_sendsBothHtmlAndText_andReplyTo() {
        Map<String, Object> payload = emailService.buildPayload(
                "a@b.com", "Subject", "plain", "<p>html</p>", "product-7@reply.luqmah.app");

        assertEquals("plain", payload.get("text"));
        assertEquals("<p>html</p>", payload.get("html"));
        assertEquals("product-7@reply.luqmah.app", payload.get("reply_to"));
        assertFalse(emailService.buildPayload("a@b.com", "S", "t", "h", null).containsKey("reply_to"));
    }

    @Test
    void outreachSend_addsBrandedHtml_andKeepsReplyTo() {
        EmailService service = spy(new EmailService());
        ReflectionTestUtils.setField(service, "inboundEmailDomain", "reply.luqmah.app");
        doReturn(true).when(service).sendEmail(anyString(), anyString(), anyString(), anyString(), any());

        String replyTo = service.buildReplyToAddress(7L);
        String body = service.buildManufacturerEmail("<b>Bears</b>", "Candy Co", List.of("Gelatin"));
        service.sendEmail("info@candy.com", "Halal Status Inquiry - <b>Bears</b>", body, replyTo);

        assertEquals("product-7@reply.luqmah.app", replyTo);
        verify(service).sendEmail(eq("info@candy.com"), eq("Halal Status Inquiry - <b>Bears</b>"), eq(body),
                contains("We&#39;re currently reviewing &lt;b&gt;Bears&lt;/b&gt;"), eq("product-7@reply.luqmah.app"));
    }

    @Test
    void adminAlertSend_addsBrandedHtml_noReplyTo() {
        EmailService service = spy(new EmailService());
        doReturn(true).when(service).sendEmail(anyString(), anyString(), anyString(), anyString(), any());

        service.sendEmail("admin@luqmah.app", "No reply from manufacturer: X", "The manufacturer of X has not replied.");

        verify(service).sendEmail(eq("admin@luqmah.app"), eq("No reply from manufacturer: X"),
                eq("The manufacturer of X has not replied."), contains("https://luqmah.app/icon-192.png"), isNull());
    }
}
