package com.vecv.snop.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.util.Map;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class AuditLogStateStoreTest {

    @Test
    void readsLatestSnapshotForTheHashedScopeKey() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ResultSet resultSet = mock(ResultSet.class);
        doAnswer(invocation -> {
            RowMapper<Object> mapper = invocation.getArgument(1);
            String key = invocation.getArgument(2);
            when(resultSet.getString("fact_planning")).thenReturn(key, key);
            when(resultSet.getLong("id")).thenReturn(27L, 16L);
            when(resultSet.getString("note")).thenReturn(
                    "{\"operation\":\"OVERRIDE\",\"reason\":\"latest\"}",
                    "{\"operation\":\"REASON\",\"reason\":\"older\"}");
            return java.util.List.of(mapper.mapRow(resultSet, 0), mapper.mapRow(resultSet, 1));
        }).when(jdbcTemplate).query(anyString(), any(RowMapper.class), any());
        AuditLogStateStore store = new AuditLogStateStore(jdbcTemplate, new ObjectMapper());

        Map<String, AuditLogStateStore.State> states = store.findLatestByFert(
                "RUN-1", "D-CSM-N", "P-VERT-HD", java.util.List.of("P-FERT-HD-1"));

        assertThat(states).containsEntry("P-FERT-HD-1", new AuditLogStateStore.State(27L, "latest"));
    }

    @Test
    void storesMaximumLengthReasonWithoutExceedingAuditNoteLimit() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(27L);
        AuditLogStateStore store = new AuditLogStateStore(jdbcTemplate, new ObjectMapper());

        AuditLogStateStore.State state = store.append("r".repeat(100), "c".repeat(100),
                "v".repeat(100), "f".repeat(100), "user", "VECV", "REASON",
                null, null, "r".repeat(500));

        assertThat(state).isEqualTo(new AuditLogStateStore.State(27L, "r".repeat(500)));
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForObject(contains("RETURNING id"), eq(Long.class), parameters.capture());
        assertThat(((String) parameters.getValue()[7]).length()).isLessThanOrEqualTo(1000);
    }
}