package com.vecv.snop.api.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vecv.snop.domain.FactPlanning;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DecimalFactValueTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void saveRequestPreservesFourFractionalDigits() throws Exception {
        IndentDtos.CellSaveRequest request = objectMapper.readValue(
            "{\"value\":12.3456,\"expectedVersion\":0}", IndentDtos.CellSaveRequest.class);

        assertThat(request.value().toString()).isEqualTo("12.3456");
    }

    @Test
    void factPlanningPreservesFourFractionalDigits() throws Exception {
        FactPlanning fact = objectMapper.readValue("{\"value\":12.3456}", FactPlanning.class);

        assertThat(fact.getValue().toString()).isEqualTo("12.3456");
    }

    @Test
    void responseJsonPreservesFourFractionalDigits() throws Exception {
        IndentDtos.IndentCell response = new IndentDtos.IndentCell(
                "F-1", "DomDealerIndent", "2026-M08-PW1", "P-1", "D-1",
                new BigDecimal("12.3456"), 1, null);

        String json = objectMapper.writeValueAsString(response);

        assertThat(objectMapper.readTree(json).get("value").decimalValue())
                .isEqualByComparingTo(new BigDecimal("12.3456"));
    }

            @Test
            void saveRequestEnforcesNumeric18Scale4() {
            assertThat(validator.validate(new IndentDtos.CellSaveRequest(new BigDecimal("99999999999999.9999"), 0)))
                .isEmpty();
            assertThat(validator.validate(new IndentDtos.CellSaveRequest(new BigDecimal("1.23456"), 0)))
                .isNotEmpty();
            assertThat(validator.validate(new IndentDtos.CellSaveRequest(new BigDecimal("100000000000000.0000"), 0)))
                .isNotEmpty();
            }
}