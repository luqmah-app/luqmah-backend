package com.halalsnap.halalsnap_backend.service;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Scores a Hunter email on how likely it is to be the right inbox for a consumer
 * halal question. Higher is better. Role, department and market all count.
 */
public final class EmailScorer {

    public static final int DISQUALIFIED = -1000;

    private EmailScorer() {}

    // consumer-relations words (several languages)
    private static final List<String> STRONG = List.of(
            "consumer", "customer", "verbraucher", "consommateur", "consumidor",
            "consumatori", "cliente", "clienti", "kunden", "careline");

    // general contact words
    private static final List<String> MEDIUM = List.of(
            "contact", "kontakt", "contatti", "contacto", "service", "servicio", "servizio",
            "care", "relations", "support", "info", "hello", "enquir", "inquir", "question", "halal");

    // inboxes that should never get our question
    private static final List<String> BAD_SUBSTRINGS = List.of(
            "privacy", "gdpr", "datenschutz", "press", "media", "career", "recruit", "talent",
            "invoice", "billing", "account", "finance", "sales", "marketing", "promo", "contest",
            "concours", "gewinnspiel", "newsletter", "noreply", "no-reply", "donotreply",
            "webmaster", "security", "abuse", "investor", "legal", "jobs", "unsubscribe");

    private static final Set<String> BAD_TOKENS = Set.of("dpo", "pr", "hr", "ir", "job");

    private static final Set<String> BAD_DEPARTMENTS = Set.of("legal", "hr", "finance", "sales", "marketing");

    // country markers inside the local part (short ones must be a whole token)
    private static final Map<String, List<String>> MARKET_TOKENS = Map.ofEntries(
            Map.entry("US", List.of("us", "usa")),
            Map.entry("CA", List.of("ca", "can", "canada")),
            Map.entry("FR", List.of("fr", "fra", "france")),
            Map.entry("DE", List.of("de", "deu", "ger", "germany", "deutschland")),
            Map.entry("UK", List.of("uk", "gb")),
            Map.entry("IT", List.of("it", "ita", "italy", "italia")),
            Map.entry("ES", List.of("es", "esp", "spain", "espana")),
            Map.entry("NL", List.of("nl", "netherlands")),
            Map.entry("BE", List.of("be", "bel", "belgium")),
            Map.entry("PT", List.of("pt", "portugal")),
            Map.entry("DK", List.of("dk", "denmark")),
            Map.entry("PL", List.of("pl", "poland", "polska")),
            Map.entry("RU", List.of("ru", "rus", "russia")),
            Map.entry("GR", List.of("gr", "greece")),
            Map.entry("JP", List.of("jp", "japan")),
            Map.entry("IN", List.of("in", "india")),
            Map.entry("CZ", List.of("cz", "ceska")),
            Map.entry("AR", List.of("ar", "arg", "argentina")),
            Map.entry("MX", List.of("mx", "mexico")),
            Map.entry("BR", List.of("br", "brasil", "brazil")),
            Map.entry("AU", List.of("au", "australia")),
            Map.entry("CH", List.of("ch", "swiss", "suisse", "schweiz")),
            Map.entry("TR", List.of("tr", "turkey", "turkiye")),
            Map.entry("SA", List.of("ksa", "saudi")),
            Map.entry("AE", List.of("ae", "uae")),
            Map.entry("CN", List.of("cn", "china")));

    // email domain endings that point to a market
    private static final Map<String, String> TLD_MARKETS = Map.ofEntries(
            Map.entry("us", "US"), Map.entry("ca", "CA"), Map.entry("fr", "FR"), Map.entry("de", "DE"),
            Map.entry("uk", "UK"), Map.entry("it", "IT"), Map.entry("es", "ES"), Map.entry("nl", "NL"),
            Map.entry("be", "BE"), Map.entry("pt", "PT"), Map.entry("dk", "DK"), Map.entry("pl", "PL"),
            Map.entry("ru", "RU"), Map.entry("gr", "GR"), Map.entry("jp", "JP"), Map.entry("in", "IN"),
            Map.entry("cz", "CZ"), Map.entry("ar", "AR"), Map.entry("mx", "MX"), Map.entry("br", "BR"),
            Map.entry("au", "AU"), Map.entry("ch", "CH"), Map.entry("tr", "TR"), Map.entry("sa", "SA"),
            Map.entry("ae", "AE"), Map.entry("cn", "CN"));

    // markets close enough that a mismatch isn't penalized
    private static final Map<String, Set<String>> NEIGHBORS = Map.of(
            "US", Set.of("CA"),
            "CA", Set.of("US"));

    public static int score(HunterService.HunterEmail email, String productMarket) {
        if (email == null || email.value() == null || !email.value().contains("@")) {
            return DISQUALIFIED;
        }

        String address = email.value().toLowerCase();
        String local = address.substring(0, address.indexOf('@'));
        String domain = address.substring(address.indexOf('@') + 1);
        Set<String> tokens = new HashSet<>(Arrays.asList(local.split("[._+\\-0-9]+")));
        String department = email.department() == null ? "" : email.department().toLowerCase();

        for (String bad : BAD_SUBSTRINGS) {
            if (local.contains(bad)) return DISQUALIFIED;
        }
        for (String token : tokens) {
            if (BAD_TOKENS.contains(token)) return DISQUALIFIED;
        }
        if (BAD_DEPARTMENTS.contains(department)) return DISQUALIFIED;

        // role words, capped so stacking several doesn't run away
        int keywordScore = 0;
        for (String word : STRONG) if (local.contains(word)) keywordScore += 30;
        for (String word : MEDIUM) if (local.contains(word)) keywordScore += 20;
        int score = Math.min(keywordScore, 40);

        if ("support".equals(department)) score += 15;

        // market match against the product's barcode market
        if (productMarket != null) {
            Set<String> markets = marketsOf(local, tokens, domain);
            if (markets.contains(productMarket)) {
                score += 25;
            } else if (!markets.isEmpty()
                    && Collections.disjoint(markets, NEIGHBORS.getOrDefault(productMarket, Set.of()))) {
                score -= 25;
            }
        }

        String status = email.verification() == null ? null : email.verification().status();
        if ("valid".equals(status)) score += 10;
        else if ("accept_all".equals(status)) score += 3;

        // confidence only as a tiebreaker (0 to 10 points)
        if (email.confidence() != null) score += email.confidence() / 10;

        return score;
    }

    private static Set<String> marketsOf(String local, Set<String> tokens, String domain) {
        Set<String> found = new HashSet<>();
        for (Map.Entry<String, List<String>> entry : MARKET_TOKENS.entrySet()) {
            for (String marker : entry.getValue()) {
                boolean hit = marker.length() >= 5 ? local.contains(marker) : tokens.contains(marker);
                if (hit) {
                    found.add(entry.getKey());
                    break;
                }
            }
        }
        String tld = domain.substring(domain.lastIndexOf('.') + 1);
        String tldMarket = TLD_MARKETS.get(tld);
        if (tldMarket != null) found.add(tldMarket);
        return found;
    }
}