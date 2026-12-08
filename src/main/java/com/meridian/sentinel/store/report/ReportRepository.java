package com.meridian.sentinel.store.report;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepository {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReportRepository.class);
    private static final Pattern SCHEMA_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");

    private final JdbcTemplate jdbc;
    private final ResourceLoader resources;

    public ReportRepository(JdbcTemplate jdbc, ResourceLoader resources) {
        this.jdbc = jdbc;
        this.resources = resources;
    }

    public List<Map<String, Object>> rejectedBySourceAndDay(String schema, String sourceSystem, LocalDate businessDate) {
        validateRange(businessDate, businessDate);
        selectSchema(schema);
        return query(sql("q1-rejected-by-source-day.sql"), sourceSystem, Date.valueOf(businessDate));
    }

    public List<Map<String, Object>> eventVersions(String schema, String eventKey) {
        required(eventKey, "eventKey", 64);
        selectSchema(schema);
        return query(sql("q2-event-versions.sql"), eventKey);
    }

    public List<Map<String, Object>> openSignificantTrades(String schema) {
        selectSchema(schema);
        return query(sql("q3-open-significant-trades.sql"));
    }

    public List<Map<String, Object>> alertsForSubject(String schema, String uid) {
        required(uid, "subjectUid", 20);
        selectSchema(schema);
        return query(sql("q4-alert-subject.sql"), uid);
    }

    public List<Map<String, Object>> significantBreaches(String schema) {
        selectSchema(schema);
        return query(sql("q5-significant-breach.sql"));
    }

    public List<Map<String, Object>> dailySourceCounts(String schema, LocalDate startDate, LocalDate endDate) {
        validateRange(startDate, endDate);
        selectSchema(schema);
        Date start = Date.valueOf(startDate);
        Date end = Date.valueOf(endDate);
        return query(sql("q6-daily-source-counts.sql"),
                start, end, start, end, start, end, start, end);
    }

    public void validateQueryResources() {
        for (String file : List.of(
                "q1-rejected-by-source-day.sql",
                "q2-event-versions.sql",
                "q3-open-significant-trades.sql",
                "q4-alert-subject.sql",
                "q5-significant-breach.sql",
                "q6-daily-source-counts.sql")) {
            String query = sql(file);
            if (query == null || query.isBlank()) {
                throw new IllegalStateException("Empty report SQL resource: " + file);
            }
        }
    }

    private void selectSchema(String schema) {
        if (schema == null || schema.isBlank()) {
            throw new IllegalArgumentException("Report schema must be explicitly supplied.");
        }
        if (!SCHEMA_PATTERN.matcher(schema).matches()) {
            throw new IllegalArgumentException("Invalid report schema identifier: " + schema);
        }
        String product = jdbc.execute((ConnectionCallback<String>) connection ->
                connection.getMetaData().getDatabaseProductName());
        String quoted = "\"" + schema.replace("\"", "\"\"") + "\"";
        if (product != null && product.toLowerCase(Locale.ROOT).contains("postgresql")) {
            jdbc.execute("SET search_path TO " + quoted);
        } else if (product != null && product.toLowerCase(Locale.ROOT).contains("oracle")) {
            String oracleSchema = "public".equalsIgnoreCase(schema) ? "SENTINEL" : schema.toUpperCase(Locale.ROOT);
            jdbc.execute("ALTER SESSION SET CURRENT_SCHEMA = " + oracleSchema);
        } else {
            throw new IllegalArgumentException("Unsupported database for reports: " + product);
        }
        LOGGER.debug("Selected report schema schema={} product={}", schema, product);
    }

    private List<Map<String, Object>> query(String sql, Object... parameters) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, parameters);
        List<Map<String, Object>> normalized = new java.util.ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> lower = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                lower.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
            }
            normalized.add(lower);
        }
        return normalized;
    }

    private String sql(String file) {
        try (var stream = resources.getResource("classpath:sql/reports/" + file).getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to read report SQL resource " + file, exception);
        }
    }

    private void validateRange(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("Report start and end dates are required.");
        }
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Report end date must not precede start date.");
        }
    }

    private String required(String value, String field, int maximum) {
        if (value == null || value.isBlank()
                || value.codePointCount(0, value.length()) > maximum
                || value.getBytes(StandardCharsets.UTF_8).length > maximum) {
            throw new IllegalArgumentException(field + " is required and must fit its column.");
        }
        return value;
    }
}
