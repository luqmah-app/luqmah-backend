package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.model.IngredientRule;
import com.halalsnap.halalsnap_backend.model.ProductStatus;
import com.halalsnap.halalsnap_backend.repository.IngredientRuleRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class IngredientRuleService {

    private static final int MIN_PREFIX_LENGTH = 5;

    // Known safe collisions: text words that must NOT prefix-match a shorter key.
    // Keyed by the normalized rule key -> set of normalized text words to ignore for that key.
    private static final Map<String, Set<String>> PREFIX_EXCEPTIONS = Map.of(
            "malt", Set.of("maltodextrin", "maltitol", "maltose")
    );

    private final IngredientRuleRepository ingredientRuleRepository;

    // normalized key -> rule
    private final Map<String, IngredientRule> exactLookup = new HashMap<>();
    // ordered list of (normalized key, rule) for word/prefix scanning
    private final List<KeyEntry> keyEntries = new ArrayList<>();

    public IngredientRuleService(IngredientRuleRepository ingredientRuleRepository) {
        this.ingredientRuleRepository = ingredientRuleRepository;
    }

    @PostConstruct
    public void loadRules() {
        exactLookup.clear();
        keyEntries.clear();

        for (IngredientRule rule : ingredientRuleRepository.findAll()) {
            registerKey(rule.getIngredient(), rule);
            if (rule.getAliases() != null) {
                for (String alias : rule.getAliases()) {
                    registerKey(alias, rule);
                }
            }
        }
        System.out.println("Loaded " + exactLookup.size() + " ingredient keys, "
                + keyEntries.size() + " key entries");
    }

    private void registerKey(String rawKey, IngredientRule rule) {
        String key = normalize(rawKey);
        if (key.isEmpty()) return;
        exactLookup.putIfAbsent(key, rule);
        keyEntries.add(new KeyEntry(key, rule));
    }

    /**
     * Evaluate a product's raw ingredient text.
     * Correctness-first: HARAM > DOUBTFUL > HALAL. Anything not matched is halal.
     * Matching per ingredient piece: exact, then per-word (whole word or prefix len>=5).
     */
    public VerdictResult evaluate(String ingredientsText) {
        List<IngredientRule> matched = matchRules(ingredientsText);

        ProductStatus status = ProductStatus.HALAL;
        List<String> flagged = new ArrayList<>();
        List<String> reasons = new ArrayList<>();

        for (IngredientRule rule : matched) {
            flagged.add(rule.getIngredient());
            if (rule.getReason() != null) {
                reasons.add(rule.getIngredient() + ": " + rule.getReason());
            }
            if (rule.getStatus() == ProductStatus.HARAM) {
                status = ProductStatus.HARAM;
            } else if (rule.getStatus() == ProductStatus.DOUBTFUL && status != ProductStatus.HARAM) {
                status = ProductStatus.DOUBTFUL;
            }
        }

        return new VerdictResult(status, flagged, String.join("; ", reasons));
    }

    private List<IngredientRule> matchRules(String ingredientsText) {
        List<IngredientRule> matched = new ArrayList<>();
        if (ingredientsText == null || ingredientsText.isBlank()) {
            return matched;
        }

        String[] parts = ingredientsText.split("[,:;]");
        for (String part : parts) {
            String key = normalize(part);
            if (key.isEmpty()) continue;

            // 1. exact piece match (highest confidence)
            IngredientRule exact = exactLookup.get(key);
            if (exact != null) {
                if (!matched.contains(exact)) matched.add(exact);
                continue;
            }

            // 2. per-word matching against every key
            String[] words = key.split(" ");
            for (KeyEntry entry : keyEntries) {
                if (matched.contains(entry.key() != null ? entry.rule() : null)) {
                    // already matched this rule; skip
                }
                if (matched.contains(entry.rule())) continue;

                if (wordMatches(words, entry.key())) {
                    matched.add(entry.rule());
                }
            }
        }
        return matched;
    }

    /**
     * A key matches a piece if any word in the piece equals the key,
     * or (for keys of length >= MIN_PREFIX_LENGTH) starts with the key,
     * unless that word is a known safe exception for this key.
     */
    private boolean wordMatches(String[] words, String key) {
        Set<String> exceptions = PREFIX_EXCEPTIONS.getOrDefault(key, Set.of());
        boolean multiWordKey = key.contains(" ");

        if (multiWordKey) {
            // multi-word key: match if the whole key appears as a contiguous substring token-wise
            String joined = String.join(" ", words);
            return (" " + joined + " ").contains(" " + key + " ")
                    || joined.equals(key)
                    || joined.startsWith(key + " ")
                    || joined.endsWith(" " + key)
                    || joined.contains(" " + key + " ");
        }

        for (String w : words) {
            if (exceptions.contains(w)) continue;
            if (w.equals(key)) return true;
            if (key.length() >= MIN_PREFIX_LENGTH && w.startsWith(key)) return true;
        }
        return false;
    }

    /** Normalize: lowercase, strip accents, strip punctuation, collapse whitespace. */
    private String normalize(String s) {
        if (s == null) return "";
        s = s.toLowerCase().trim();
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replaceAll("[\\[\\]()]", " ");
        s = s.replaceAll("[^a-z0-9 ]", " ");
        s = s.replaceAll("\\s+", " ").trim();
        return s;
    }

    private record KeyEntry(String key, IngredientRule rule) {}

    public record VerdictResult(ProductStatus status, List<String> flaggedIngredients, String reason) {}
}