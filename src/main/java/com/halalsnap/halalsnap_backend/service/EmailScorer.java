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

    // consumer-relations words (several languages); "affairs" as in consumer.affairs@
    private static final List<String> STRONG = List.of(
            "consumer", "customer", "verbraucher", "consommateur", "consumidor",
            "consumatori", "cliente", "clienti", "kunden", "careline", "affairs");

    // general contact words
    private static final List<String> MEDIUM = List.of(
            "contact", "kontakt", "contatti", "contacto", "service", "servicio", "servizio",
            "care", "relations", "support", "info", "hello", "enquir", "inquir", "question", "halal");

    // inboxes that should never get our question
    private static final List<String> BAD_SUBSTRINGS = List.of(
            "privacy", "gdpr", "datenschutz", "press", "media", "career", "recruit", "talent",
            "invoice", "billing", "account", "finance", "sales", "marketing", "promo", "contest",
            "concours", "gewinnspiel", "newsletter", "noreply", "no-reply", "donotreply",
            "webmaster", "security", "abuse", "investor", "legal", "jobs", "unsubscribe",
            "foodservice", "publicrelations",
            "import", "export", "supplier", "procurement", "purchasing");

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
            Map.entry("CN", List.of("cn", "china")),
            Map.entry("ZA", List.of("za", "rsa", "africa")),
            Map.entry("FI", List.of("fi", "fin", "finland")),
            Map.entry("AT", List.of("at", "aut", "austria")),
            Map.entry("IE", List.of("ie", "ireland")),
            Map.entry("NZ", List.of("nz", "zealand")),
            Map.entry("PE", List.of("pe", "peru")),
            Map.entry("CL", List.of("cl", "chile")),
            Map.entry("BG", List.of("bg", "bulgaria")),
            Map.entry("SE", List.of("se", "swe", "sweden")),
            Map.entry("NO", List.of("norway")),
            Map.entry("HU", List.of("hu", "hungary")),
            Map.entry("RO", List.of("ro", "romania")),
            Map.entry("SK", List.of("sk", "slovakia")),
            Map.entry("HR", List.of("croatia")),
            Map.entry("IL", List.of("il", "israel")),
            Map.entry("SG", List.of("sg", "singapore")),
            Map.entry("MY", List.of("malaysia")),
            Map.entry("PH", List.of("ph", "philippines")),
            Map.entry("ID", List.of("indonesia")),
            Map.entry("TH", List.of("th", "thailand")),
            Map.entry("VN", List.of("vn", "vietnam")),
            Map.entry("KR", List.of("kr", "korea")),
            Map.entry("TW", List.of("tw", "taiwan")),
            Map.entry("HK", List.of("hk")));

    // email domain endings that point to a market
    private static final Map<String, String> TLD_MARKETS = Map.ofEntries(
            Map.entry("us", "US"), Map.entry("ca", "CA"), Map.entry("fr", "FR"), Map.entry("de", "DE"),
            Map.entry("uk", "UK"), Map.entry("it", "IT"), Map.entry("es", "ES"), Map.entry("nl", "NL"),
            Map.entry("be", "BE"), Map.entry("pt", "PT"), Map.entry("dk", "DK"), Map.entry("pl", "PL"),
            Map.entry("ru", "RU"), Map.entry("gr", "GR"), Map.entry("jp", "JP"), Map.entry("in", "IN"),
            Map.entry("cz", "CZ"), Map.entry("ar", "AR"), Map.entry("mx", "MX"), Map.entry("br", "BR"),
            Map.entry("au", "AU"), Map.entry("ch", "CH"), Map.entry("tr", "TR"), Map.entry("sa", "SA"),
            Map.entry("ae", "AE"), Map.entry("cn", "CN"));

    // two-letter domain endings used as generic names, not as a country (tyson.io)
    private static final Set<String> GENERIC_TLDS = Set.of("co", "io", "ai", "me", "tv");

    // any other country-code domain we don't map by name, e.g. conagra.com.pe
    private static final String OTHER_COUNTRY = "OTHER";

    // markets close enough that a mismatch isn't penalized
    private static final Map<String, Set<String>> NEIGHBORS = Map.of(
            "US", Set.of("CA"),
            "CA", Set.of("US"));

    // words in a company name that say nothing about which company it is
    private static final Set<String> GENERIC_COMPANY_WORDS = Set.of(
            "the", "and", "inc", "co", "corp", "corporation", "company", "companies", "llc", "ltd",
            "group", "holdings", "brand", "brands", "food", "foods", "international", "intl", "usa");

    // second-level labels in domains like brand.co.uk, so the company label is the one before
    private static final Set<String> SECOND_LEVEL = Set.of("co", "com", "org", "net", "ac", "gov");

    static final int DOMAIN_MATCH = 15;
    static final int DOMAIN_MISMATCH = -30;
    static final int ORG_DOMAIN = -30;
    static final int MARKET_MATCH = 25;
    static final int MARKET_MISMATCH = -50;

    public static int score(HunterService.HunterEmail email, String productMarket, String companyName) {
        if (email == null || email.value() == null || !email.value().contains("@")) {
            return DISQUALIFIED;
        }

        String address = email.value().toLowerCase();
        String local = address.substring(0, address.indexOf('@'));
        String domain = address.substring(address.indexOf('@') + 1);
        Set<String> tokens = new HashSet<>(Arrays.asList(local.split("[._+\\-0-9]+")));
        String department = email.department() == null ? "" : email.department().toLowerCase();

        // also check with separators removed, so food.service@ is caught like foodservice@
        String compactLocal = local.replaceAll("[._+\\-]", "");
        for (String bad : BAD_SUBSTRINGS) {
            if (local.contains(bad) || compactLocal.contains(bad)) return DISQUALIFIED;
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

        String[] labels = domain.split("\\.");
        int companyLabelIndex = companyLabelIndex(labels);

        // market match against the target market
        if (productMarket != null) {
            Set<String> markets = marketsOf(local, tokens, labels, companyLabelIndex);
            // a country joined to a role word (infouk@) only counts against; contactus@ is not "US"
            Set<String> joined = joinedMarkets(tokens);
            joined.remove(productMarket);
            markets.addAll(joined);

            // the market bonus needs a consumer/support signal, so import_usa@ doesn't pass on "usa" alone
            boolean roleSignal = keywordScore > 0 || "support".equals(department);
            if (markets.contains(productMarket)) {
                if (roleSignal) score += MARKET_MATCH;
            } else if (!markets.isEmpty()
                    && Collections.disjoint(markets, NEIGHBORS.getOrDefault(productMarket, Set.of()))) {
                score += MARKET_MISMATCH;
            }
        }

        // the domain should belong to the company we searched for (Hunter picks the domain itself)
        Set<String> companyWords = companyWords(companyName);
        if (!companyWords.isEmpty()) {
            String companyLabel = labels[companyLabelIndex];
            boolean match = companyWords.stream().anyMatch(word -> companyLabel.contains(word)
                    || (word.endsWith("s") && companyLabel.contains(word.substring(0, word.length() - 1))));
            score += match ? DOMAIN_MATCH : DOMAIN_MISMATCH;
        }

        // nonprofits (.org, .org.uk) rarely answer for a food manufacturer
        if (labels[labels.length - 1].equals("org")
                || (labels.length >= 3 && labels[labels.length - 2].equals("org"))) {
            score += ORG_DOMAIN;
        }

        String status = email.verification() == null ? null : email.verification().status();
        if ("valid".equals(status)) score += 10;
        else if ("accept_all".equals(status)) score += 3;

        // confidence only as a tiebreaker (0 to 10 points)
        if (email.confidence() != null) score += email.confidence() / 10;

        return score;
    }

    /** Index of the label that names the company: "brand" in uk.brand.com and brand.co.uk. */
    private static int companyLabelIndex(String[] labels) {
        int last = labels.length - 1;
        if (labels.length >= 3 && labels[last].length() == 2 && SECOND_LEVEL.contains(labels[last - 1])) {
            return last - 2;
        }
        return Math.max(last - 1, 0);
    }

    private static Set<String> companyWords(String companyName) {
        Set<String> words = new HashSet<>();
        if (companyName == null) {
            return words;
        }
        // drop apostrophes first so "Hershey's" becomes "hersheys", not "hershey" + "s"
        for (String word : companyName.toLowerCase().replace("'", "").replace("’", "").split("[^a-z0-9]+")) {
            if (word.length() >= 3 && !GENERIC_COMPANY_WORDS.contains(word)) {
                words.add(word);
            }
        }
        return words;
    }

    private static Set<String> marketsOf(String local, Set<String> tokens, String[] labels, int companyLabelIndex) {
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

        // subdomains before the company label, e.g. "uk" in info@uk.brand.com
        for (int i = 0; i < companyLabelIndex; i++) {
            for (Map.Entry<String, List<String>> entry : MARKET_TOKENS.entrySet()) {
                if (entry.getValue().contains(labels[i])) {
                    found.add(entry.getKey());
                }
            }
        }

        String tld = labels[labels.length - 1];
        String tldMarket = TLD_MARKETS.get(tld);
        if (tldMarket != null) {
            found.add(tldMarket);
        } else if (tld.length() == 2 && !GENERIC_TLDS.contains(tld)) {
            found.add(OTHER_COUNTRY);
        }
        return found;
    }

    /** Markets written straight onto a role word with no separator, e.g. infouk or frcontact. */
    private static Set<String> joinedMarkets(Set<String> tokens) {
        Set<String> found = new HashSet<>();
        for (String token : tokens) {
            for (Map.Entry<String, List<String>> entry : MARKET_TOKENS.entrySet()) {
                for (String marker : entry.getValue()) {
                    if (marker.length() > 3 || token.length() <= marker.length()) continue;
                    String rest = token.endsWith(marker) ? token.substring(0, token.length() - marker.length())
                            : token.startsWith(marker) ? token.substring(marker.length()) : null;
                    if (rest != null && (STRONG.contains(rest) || MEDIUM.contains(rest))) {
                        found.add(entry.getKey());
                    }
                }
            }
        }
        return found;
    }
}