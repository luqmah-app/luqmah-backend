package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.model.ProductStatus;

/**
 * Shared Luqmah HTML email layout. Email clients ignore most CSS, so it is table-based with
 * inline styles only. Every dynamic value must go through escape().
 */
public final class EmailLayout {

    private static final String FONT = "Arial, Helvetica, sans-serif";
    private static final String INK = "#2A1810";
    private static final String EMBER = "#C93F12";
    private static final String OAT = "#FFF3E6";

    private EmailLayout() {
    }

    /** Wraps already-escaped body HTML in the branded header, card and footer. */
    public static String wrap(String bodyHtml) {
        return "<!DOCTYPE html>"
                + "<html><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                + "<title>Luqmah</title></head>"
                + "<body style=\"margin:0;padding:0;background-color:" + OAT + ";\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                + " style=\"background-color:" + OAT + ";\"><tr><td align=\"center\" style=\"padding:24px 12px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                + " style=\"max-width:600px;width:100%;\">"
                // header
                + "<tr><td style=\"padding:0 0 16px 0;\">"
                + "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>"
                + "<td style=\"vertical-align:middle;\">"
                + "<img src=\"https://luqmah.app/icon-192.png\" width=\"48\" height=\"48\" alt=\"Luqmah\""
                + " style=\"display:block;border:0;border-radius:10px;\"></td>"
                + "<td style=\"vertical-align:middle;padding-left:12px;font-family:" + FONT + ";font-size:22px;"
                + "font-weight:bold;color:" + INK + ";\">Luqmah</td>"
                + "</tr></table></td></tr>"
                // card
                + "<tr><td style=\"background-color:#FFFFFF;border-radius:12px;padding:28px;font-family:" + FONT
                + ";font-size:15px;line-height:1.6;color:" + INK + ";\">"
                + bodyHtml
                + "</td></tr>"
                // footer
                + "<tr><td style=\"padding:16px 4px 0 4px;font-family:" + FONT + ";font-size:12px;line-height:1.5;"
                + "color:" + INK + ";\">"
                + "Luqmah helps Muslim consumers in the US check whether food products are halal.<br>"
                + "Questions? <a href=\"mailto:support@luqmah.app\" style=\"color:" + EMBER + ";\">support@luqmah.app</a>"
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }

    /** Plain-text body as escaped paragraphs inside the layout, so the HTML says exactly what the text says. */
    public static String fromText(String text) {
        StringBuilder body = new StringBuilder();
        for (String paragraph : (text == null ? "" : text).split("\n\n")) {
            body.append("<p style=\"margin:0 0 14px 0;\">")
                    .append(escape(paragraph).replace("\n", "<br>"))
                    .append("</p>");
        }
        return wrap(body.toString());
    }

    /** Waitlist verdict update. The verdict is always shown as a word, never as color alone. */
    public static String verdictUpdate(String productName, ProductStatus status) {
        // brand verdict colors (BRAND.md section 4): tint background with the verdict's text color
        String label;
        String tint;
        String text;
        switch (status) {
            case HALAL -> { label = "Halal"; tint = "#E3F4EA"; text = "#14563A"; }
            case DOUBTFUL -> { label = "Doubtful"; tint = "#FFF1CC"; text = "#6B4A00"; }
            case HARAM -> { label = "Haram"; tint = "#FBE3EA"; text = "#7A1535"; }
            default -> { label = "Checking"; tint = "#F3EAE1"; text = "#4E3A2E"; }
        }
        return wrap("<p style=\"margin:0 0 14px 0;\">The verdict for <strong>" + escape(productName)
                + "</strong> has been updated.</p>"
                + "<p style=\"margin:0 0 14px 0;\">New verdict: "
                + "<span style=\"display:inline-block;padding:4px 12px;border-radius:999px;background-color:" + tint
                + ";color:" + text + ";font-weight:bold;\">" + label + "</span></p>");
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
