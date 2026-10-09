package com.halalsnap.halalsnap_backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halalsnap.halalsnap_backend.model.IngredientRule;
import com.halalsnap.halalsnap_backend.repository.IngredientRuleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final IngredientRuleRepository ingredientRuleRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DataSeeder(IngredientRuleRepository ingredientRuleRepository) {
        this.ingredientRuleRepository = ingredientRuleRepository;
    }

    @Override
    public void run(String... args) throws Exception {
        if (ingredientRuleRepository.count() > 0) {
            return; // already seeded
        }

        try (InputStream is = new ClassPathResource("mashbuh_seed.json").getInputStream()) {
            List<IngredientRule> rules = objectMapper.readValue(
                    is,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, IngredientRule.class)
            );
            ingredientRuleRepository.saveAll(rules);
            log.info("Seeded {} ingredient rules", rules.size());
        }
    }
}