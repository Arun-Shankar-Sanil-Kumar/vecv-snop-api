package com.vecv.snop.repository;

import com.vecv.snop.domain.FactPlanning;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(
        named = "SNOP_TEST_DATABASE_URL",
        matches = "jdbc:postgresql://[^/]+/snop_decimal_test_[A-Za-z0-9_]+(?:\\?[^\\s]*)?")
@Transactional
class FactPlanningDecimalPersistenceTest {

    @Autowired
    private FactPlanningRepository facts;

    @PersistenceContext
    private EntityManager entityManager;

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry registry) {
        String url = System.getenv("SNOP_TEST_DATABASE_URL");
        String username = System.getenv("SNOP_TEST_DATABASE_USER");
        String password = System.getenv("SNOP_TEST_DATABASE_PASSWORD");
        if (url == null || !url.matches("jdbc:postgresql://[^/]+/snop_decimal_test_[A-Za-z0-9_]+(?:\\?[^\\s]*)?")) {
            throw new IllegalStateException("SNOP_TEST_DATABASE_URL must target a dedicated snop_decimal_test_* database");
        }
        if (username == null || password == null) {
            throw new IllegalStateException("SNOP_TEST_DATABASE_USER and SNOP_TEST_DATABASE_PASSWORD are required");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.sql.init.mode", () -> "never");
    }

    @Test
    void savesAndReadsFourFractionalDigitsThroughJpa() {
        FactPlanning fact = new FactPlanning();
        fact.setFactId("DECIMAL-" + UUID.randomUUID());
        fact.setScenario("SC-BASE");
        fact.setMeasure("DomDealerIndent");
        fact.setPeriod("2026-M08-PW1");
        fact.setValue(new BigDecimal("12.3456"));
        fact.setUpdatedAt(Instant.now());

        FactPlanning saved = facts.saveAndFlush(fact);
        entityManager.clear();
        FactPlanning readBack = facts.findById(saved.getId()).orElseThrow();

        assertThat(readBack.getValue()).isEqualByComparingTo("12.3456");
    }
}