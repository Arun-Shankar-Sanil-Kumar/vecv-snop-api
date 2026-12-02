package com.vecv.snop.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AsmDtos {

    private AsmDtos() {
    }

    public record PeriodValue(String period, String sourcePeriod, BigDecimal submitted,
                              BigDecimal current, boolean overridden) {
    }

    public record AsmLine(String fertCode, String description, List<PeriodValue> periods,
                          BigDecimal submittedGrand, BigDecimal currentGrand, boolean overridden,
                          String reason, Long version, boolean reasonRequired, boolean open) {
    }

    public record LinesResponse(String cycleId, String clusterId, String vertical, String status,
                                Instant closesAt, boolean canEdit, int page, int pageSize,
                                long total, List<AsmLine> lines) {
    }

    public record LineFilters(List<String> subVertical, List<String> fert,
                              List<String> segment,
                              List<String> mpg, List<String> tonnage,
                              List<String> fuel, List<String> cabin,
                              List<String> status,
                              List<String> dealer, String dealerMatch) {
        public LineFilters(List<String> subVertical, List<String> fert) {
            this(subVertical, fert, null, null, null, null, null, null, null, null);
        }

        public LineFilters(List<String> subVertical, List<String> fert,
                           List<String> dealer, String dealerMatch) {
            this(subVertical, fert, null, null, null, null, null, null, dealer, dealerMatch);
        }
    }

    public record OverrideRequest(
            @JsonDeserialize(contentUsing = WholeNumberDeserializer.class) Map<String, Integer> values,
            JsonNode reason) {
    }

    public static final class WholeNumberDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
                throw JsonMappingException.from(parser, "Quantities must be whole numbers.");
            }
            return parser.getIntValue();
        }
    }

    public record VerticalRequest(String vertical) {
    }

    public record AsmProfile(String userId, String displayName, String role, AssignedCluster cluster,
                             List<String> verticals, ReportsTo reportsTo) {
    }

    public record AssignedCluster(String id, String name) {
    }

    public record ReportsTo(String name, String role, String region) {
    }

    public record CycleResponse(String cycleId, String label, String planningMonth,
                                List<String> periods, Instant closesAt, String state, int tolerancePct) {
    }

    public record SummaryResponse(String cycleId, String clusterId, String vertical, String status,
                                  Instant closesAt, int totalDealers, int submittedDealers,
                                  int lineCount, int openLines) {
    }

    public record SubmissionResponse(String taskId, String status, Instant submittedAt,
                                     Instant closesAt, int openLines) {
    }
}
