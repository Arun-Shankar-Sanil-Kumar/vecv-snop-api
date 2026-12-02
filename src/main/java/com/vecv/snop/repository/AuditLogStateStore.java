package com.vecv.snop.repository;

import com.vecv.snop.api.error.ApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditLogStateStore {

    private static final int KEY_BATCH_SIZE = 500;
    private static final String FIND_EVENTS = """
            SELECT id, fact_planning, note
            FROM snop.audit_log
            WHERE fact_planning IN (%s)
            ORDER BY fact_planning, id DESC
            """;
    private static final String INSERT_EVENT = """
            INSERT INTO snop.audit_log
                (audit_id, tenant, fact_planning, workflow_run, app_user,
                 old_value, new_value, note, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public AuditLogStateStore(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public Map<String, State> findLatestByFert(String workflowRun, String clusterId, String verticalId,
                                                Collection<String> fertIds) {
        if (fertIds.isEmpty()) {
            return Map.of();
        }
        Map<String, String> fertByKey = new LinkedHashMap<>();
        for (String fertId : fertIds) {
            fertByKey.put(stateKey(workflowRun, clusterId, verticalId, fertId), fertId);
        }
        Map<String, State> latest = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>(fertByKey.keySet());
        for (int start = 0; start < keys.size(); start += KEY_BATCH_SIZE) {
            List<String> batch = keys.subList(start, Math.min(start + KEY_BATCH_SIZE, keys.size()));
            String placeholders = String.join(", ", java.util.Collections.nCopies(batch.size(), "?"));
            List<Event> events = jdbcTemplate.query(FIND_EVENTS.formatted(placeholders),
                    (resultSet, rowNumber) -> new Event(resultSet.getLong("id"),
                            resultSet.getString("fact_planning"), resultSet.getString("note")), batch.toArray());
            for (Event event : events) {
                String fertId = fertByKey.get(event.key());
                if (fertId != null && !latest.containsKey(fertId)) {
                    latest.put(fertId, new State(event.id(), reasonFrom(event.note())));
                }
            }
        }
        return Map.copyOf(latest);
    }

    public State append(String workflowRun, String clusterId, String verticalId, String fertId,
                        String userId, String tenant, String operation,
                        java.math.BigDecimal oldTotal, java.math.BigDecimal newTotal, String reason) {
        String note = note(operation, clusterId, verticalId, fertId, reason);
        String key = stateKey(workflowRun, clusterId, verticalId, fertId);
        Long generatedId = jdbcTemplate.queryForObject(INSERT_EVENT, Long.class,
            "ASM-" + UUID.randomUUID(), tenant, key, workflowRun, userId,
            oldTotal, newTotal, note, userId, userId);
        if (generatedId == null) {
            throw new IllegalStateException("The audit log did not return its generated id.");
        }
        return new State(generatedId.longValue(), reason);
    }

    private String note(String operation, String clusterId, String verticalId, String fertId, String reason) {
        try {
            String note = objectMapper.writeValueAsString(new StateNote(operation, clusterId, verticalId, fertId, reason));
            if (note.length() > 1000) {
                throw ApiException.unprocessable("ERR_REASON_TOO_LONG",
                        "The reason and line scope exceed the audit log's storage limit.");
            }
            return note;
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize the audit state event.", exception);
        }
    }

    private String reasonFrom(String note) {
        try {
            JsonNode json = objectMapper.readTree(note);
            JsonNode reason = json == null ? null : json.get("reason");
            return reason == null || reason.isNull() ? null : reason.asText();
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not read the audit state event.", exception);
        }
    }

    private static String stateKey(String workflowRun, String clusterId, String verticalId, String fertId) {
        StringBuilder value = new StringBuilder();
        appendKeyPart(value, workflowRun);
        appendKeyPart(value, clusterId);
        appendKeyPart(value, verticalId);
        appendKeyPart(value, fertId);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.toString().getBytes(StandardCharsets.UTF_8));
            return "ASM-" + java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private static void appendKeyPart(StringBuilder target, String value) {
        target.append(value.length()).append(':').append(value);
    }

    public record State(long version, String reason) {
    }

    private record Event(long id, String key, String note) {
    }

    private record StateNote(String operation, String cluster, String vertical, String fert, String reason) {
    }
}