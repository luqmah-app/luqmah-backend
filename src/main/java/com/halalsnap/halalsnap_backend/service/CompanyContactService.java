package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.model.CompanyContact;
import com.halalsnap.halalsnap_backend.model.ContactSource;
import com.halalsnap.halalsnap_backend.repository.CompanyContactRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Picks the manufacturer email for a product. The app only covers products sold in the US,
 * so every email is judged for the US market.
 * 1. A manual (human-checked) email for any of the brand names always wins.
 * 2. Otherwise each brand name's Hunter result (cached or fresh) is scored and the best is kept.
 * Hunter picks below OUTREACH_MIN_SCORE are returned but not marked for auto-send.
 */
@Service
public class CompanyContactService {

    private static final Logger log = LoggerFactory.getLogger(CompanyContactService.class);

    public static final String TARGET_MARKET = "US";

    // brand names to try per product, to protect Hunter credits
    private static final int MAX_NAMES = 3;
    // stop trying further names once a pick is this good
    private static final int GOOD_ENOUGH = 60;

    @Value("${OUTREACH_MIN_SCORE:40}")
    private int minScore;

    private final CompanyContactRepository contactRepository;
    private final HunterService hunterService;

    public CompanyContactService(CompanyContactRepository contactRepository, HunterService hunterService) {
        this.contactRepository = contactRepository;
        this.hunterService = hunterService;
    }

    /** autoSend is true for manual emails and for Hunter picks at or above the score threshold. */
    public record ContactPick(String email, boolean autoSend) {}

    public Optional<ContactPick> resolve(String rawCompany) {
        List<String> names = splitNames(rawCompany);
        if (names.isEmpty()) {
            return Optional.empty();
        }

        // 1. a human-checked email always wins
        for (String name : names) {
            Optional<CompanyContact> manual = contactRepository
                    .findByCompanyNameAndMarket(normalize(name), TARGET_MARKET)
                    .filter(c -> c.getSource() == ContactSource.MANUAL);
            if (manual.isPresent()) {
                return Optional.of(new ContactPick(manual.get().getEmail(), true));
            }
        }

        // 2. best-scoring Hunter result across the brand names
        CompanyContact best = null;
        for (String name : names) {
            CompanyContact contact = hunterContact(name);
            if (contact != null && contact.getEmail() != null
                    && (best == null || scoreOf(contact) > scoreOf(best))) {
                best = contact;
            }
            if (best != null && scoreOf(best) >= GOOD_ENOUGH) {
                break;
            }
        }

        if (best == null) {
            return Optional.empty();
        }

        boolean autoSend = scoreOf(best) >= minScore;
        if (!autoSend) {
            log.info("Contact {} scored {} (below {}), needs review", best.getEmail(), scoreOf(best), minScore);
        }
        return Optional.of(new ContactPick(best.getEmail(), autoSend));
    }

    /** Saves or replaces a human-checked email for a company. */
    public CompanyContact saveManual(String companyName, String email) {
        String key = normalize(companyName);

        CompanyContact contact = contactRepository.findByCompanyNameAndMarket(key, TARGET_MARKET)
                .orElseGet(CompanyContact::new);
        contact.setCompanyName(key);
        contact.setMarket(TARGET_MARKET);
        contact.setEmail(email.trim());
        contact.setSource(ContactSource.MANUAL);
        contact.setScore(null);
        contact.setUpdatedAt(LocalDateTime.now());
        return contactRepository.save(contact);
    }

    public List<CompanyContact> listAll() {
        return contactRepository.findAllByOrderByCompanyNameAsc();
    }

    /** Cached Hunter result for this name, or a fresh lookup. Null if the lookup failed. */
    private CompanyContact hunterContact(String name) {
        String key = normalize(name);

        Optional<CompanyContact> cached = contactRepository.findByCompanyNameAndMarket(key, TARGET_MARKET);
        if (cached.isPresent()) {
            return cached.get();
        }

        Optional<List<HunterService.HunterEmail>> result = hunterService.findGenericEmails(name);
        if (result.isEmpty()) {
            return null; // failed or no key: don't cache, so it retries next time
        }

        HunterService.HunterEmail top = null;
        int topScore = EmailScorer.DISQUALIFIED;
        for (HunterService.HunterEmail candidate : result.get()) {
            int score = EmailScorer.score(candidate, TARGET_MARKET);
            if (score > topScore) {
                topScore = score;
                top = candidate;
            }
        }

        CompanyContact contact = new CompanyContact();
        contact.setCompanyName(key);
        contact.setMarket(TARGET_MARKET);
        contact.setSource(ContactSource.HUNTER);
        if (top != null && topScore > EmailScorer.DISQUALIFIED) {
            contact.setEmail(top.value());
            contact.setScore(topScore);
        }
        contact.setUpdatedAt(LocalDateTime.now());

        try {
            return contactRepository.save(contact);
        } catch (DataIntegrityViolationException e) {
            // another scan saved this company at the same moment; use that row
            return contactRepository.findByCompanyNameAndMarket(key, TARGET_MARKET).orElse(null);
        }
    }

    private static int scoreOf(CompanyContact contact) {
        return contact.getScore() == null ? Integer.MIN_VALUE : contact.getScore();
    }

    private static List<String> splitNames(String rawCompany) {
        if (rawCompany == null || rawCompany.isBlank()) {
            return List.of();
        }
        Set<String> seen = new LinkedHashSet<>();
        List<String> names = new ArrayList<>();
        for (String part : rawCompany.split(",")) {
            String name = part.trim();
            if (!name.isEmpty() && seen.add(normalize(name))) {
                names.add(name);
            }
            if (names.size() == MAX_NAMES) {
                break;
            }
        }
        return names;
    }

    private static String normalize(String name) {
        return name.trim().toLowerCase();
    }
}