package com.meridian.sentinel.store.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.Map;

class ExportRepositoryTest {
    @Test
    void rejectsInvalidSchemaIdentifierBeforeSqlExecution() throws Exception {
        JdbcTemplate jdbc = mockPostgresJdbc();
        ExportRepository repository = new ExportRepository(jdbc);

        assertThrows(IllegalArgumentException.class, () -> repository.export("public;DROP TABLE x",
                ExportRepository.ExportView.OUTCOME, Path.of("target", "invalid.csv")));
    }

    @Test
    void writesOutcomeHeadersAndCrLf() throws Exception {
        JdbcTemplate jdbc = mockPostgresJdbc();
        when(jdbc.queryForList("SELECT * FROM \"public\".V_OUTCOME_EXPORT")).thenReturn(List.of(Map.of(
                "messageId", "M-1", "recordIndex", "*", "eventKey", "",
                "outcome", "REJECT_ENVELOPE", "reasonCode", "ENV_INVALID",
                "createdTs", "2026-11-02T19:00:00Z")));
        ExportRepository repository = new ExportRepository(jdbc);
        Path destination = Path.of("target", "phase5-outcome.csv");

        repository.export("public", ExportRepository.ExportView.OUTCOME, destination);

        String csv = Files.readString(destination, StandardCharsets.UTF_8);
        verify(jdbc).queryForList("SELECT * FROM \"public\".V_OUTCOME_EXPORT");
        assertTrue(csv.startsWith("messageId,recordIndex,eventKey,outcome,reasonCode,createdTs\r\n"));
        assertTrue(csv.contains("M-1,*,,REJECT_ENVELOPE,ENV_INVALID,2026-11-02T19:00:00Z\r\n"));
    }

    @Test
    void hasStableViewHeadersAndClosedValuesAreNotComputedClientSide() {
        assertEquals(Arrays.asList("messageId", "recordIndex", "eventKey", "outcome", "reasonCode", "createdTs"),
                Arrays.asList(ExportRepository.ExportView.OUTCOME.headers()));
        assertEquals(Arrays.asList("eventKey", "workflowCode", "status", "closed", "versions", "lastModified"),
                Arrays.asList(ExportRepository.ExportView.STATE.headers()));
        assertEquals(Arrays.asList("messageId", "recordIndex", "eventKey", "failureClass", "reasonCode", "caseState", "replayOutcome"),
                Arrays.asList(ExportRepository.ExportView.HOSPITAL.headers()));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static JdbcTemplate mockPostgresJdbc() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(jdbc.execute(any(ConnectionCallback.class))).thenAnswer(invocation -> {
            ConnectionCallback<?> callback = invocation.getArgument(0);
            return callback.doInConnection(connection);
        });
        return jdbc;
    }
}
