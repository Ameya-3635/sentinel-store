package com.meridian.sentinel.store.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DatabaseMetaData;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

class ReportRepositoryTest {
    @Test
    void loadsAllSixReportResources() {
        ReportRepository repository = repository("PostgreSQL");
        repository.validateQueryResources();
    }

    @Test
    void rejectedReportUsesSourceAndUtcDateParameters() {
        JdbcTemplate jdbc = mockJdbc("PostgreSQL");
        when(jdbc.queryForList(any(String.class), any(Object[].class))).thenReturn(List.of(Map.of("reason_code", "SCHEMA_MISSING:ownerUid")));
        ReportRepository repository = new ReportRepository(jdbc, new DefaultResourceLoader());

        List<Map<String, Object>> rows = repository.rejectedBySourceAndDay("public", "LIMITGUARD", LocalDate.of(2026, 11, 2));

        assertEquals(1, rows.size());
        verify(jdbc).queryForList(org.mockito.ArgumentMatchers.contains("FROM FACT_FEED_RECORD"),
                org.mockito.ArgumentMatchers.eq("LIMITGUARD"), org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-02")));
    }

    @Test
    void q6UsesEightDateParametersInFourRanges() {
        JdbcTemplate jdbc = mockJdbc("PostgreSQL");
        when(jdbc.queryForList(any(String.class), any(Object[].class))).thenReturn(List.of());
        ReportRepository repository = new ReportRepository(jdbc, new DefaultResourceLoader());

        repository.dailySourceCounts("public", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 4));

        verify(jdbc).queryForList(org.mockito.ArgumentMatchers.contains("WITH RECEIVED AS"),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-02")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-04")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-02")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-04")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-02")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-04")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-02")),
                org.mockito.ArgumentMatchers.eq(Date.valueOf("2026-11-04")));
    }

    @Test
    void rejectsInvalidSchemaRangeAndLongEventKey() {
        ReportRepository repository = repository("PostgreSQL");

        assertThrows(IllegalArgumentException.class,
                () -> repository.rejectedBySourceAndDay("public;DROP TABLE", "LIMITGUARD", LocalDate.of(2026, 11, 2)));
        assertThrows(IllegalArgumentException.class,
                () -> repository.dailySourceCounts("public", LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 2)));
        assertThrows(IllegalArgumentException.class,
                () -> repository.eventVersions("public", "X".repeat(65)));
    }

    private static ReportRepository repository(String product) {
        return new ReportRepository(mockJdbc(product), new DefaultResourceLoader());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static JdbcTemplate mockJdbc(String product) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        Connection connection = mock(Connection.class);
        java.sql.DatabaseMetaData metadata = mock(java.sql.DatabaseMetaData.class);
        try {
            when(connection.getMetaData()).thenReturn(metadata);
        } catch (Exception exception) {
            throw new RuntimeException(exception);
        }
        try {
            when(metadata.getDatabaseProductName()).thenReturn(product);
        } catch (java.sql.SQLException exception) {
            throw new RuntimeException(exception);
        }
        when(jdbc.execute(any(ConnectionCallback.class))).thenAnswer(invocation -> {
            ConnectionCallback<?> callback = invocation.getArgument(0);
            try {
                return callback.doInConnection(connection);
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        return jdbc;
    }
}
