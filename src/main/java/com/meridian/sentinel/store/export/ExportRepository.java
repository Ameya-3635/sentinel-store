package com.meridian.sentinel.store.export;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ExportRepository {
    private static final Pattern SCHEMA_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");
    private final JdbcTemplate jdbc;

    public ExportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void export(String schema, ExportView view, Path destination) throws IOException {
        validateDestination(destination);
        String product = jdbc.execute((ConnectionCallback<String>) connection ->
                connection.getMetaData().getDatabaseProductName());
        if (schema == null || schema.isBlank()) {
            throw new IllegalArgumentException("Export schema must be explicitly supplied.");
        }
        if (!SCHEMA_PATTERN.matcher(schema).matches()) {
            throw new IllegalArgumentException("Invalid export schema identifier: " + schema);
        }
        String quotedSchema = "\"" + schema.replace("\"", "\"\"") + "\"";
        String qualification;
        if (product != null && product.toLowerCase(Locale.ROOT).contains("postgresql")) {
            jdbc.execute("SET search_path TO " + quotedSchema);
            qualification = quotedSchema + ".";
        } else if (product != null && product.toLowerCase(Locale.ROOT).contains("oracle")) {
            String oracleSchema = schema.toUpperCase(Locale.ROOT);
            jdbc.execute("ALTER SESSION SET CURRENT_SCHEMA = " + oracleSchema);
            qualification = oracleSchema + ".";
        } else {
            throw new IllegalArgumentException("Unsupported database for export: " + product);
        }

        List<java.util.Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM " + qualification + view.tableName());

        try (Writer writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
            writeRow(writer, view.headers());
            for (java.util.Map<String, Object> row : rows) {
                String[] values = new String[view.headers().length];
                for (int index = 0; index < view.headers().length; index++) {
                    values[index] = value(row, view.headers()[index]);
                }
                writeRow(writer, values);
            }
        }
    }

    private String value(java.util.Map<String, Object> row, String header) {
        Object value = row.get(header);
        if (value == null) {
            for (java.util.Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(header)) {
                    value = entry.getValue();
                    break;
                }
            }
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().atOffset(ZoneOffset.UTC).toString();
        }
        if (value instanceof OffsetDateTime dateTime) {
            return dateTime.withOffsetSameInstant(ZoneOffset.UTC).toString();
        }
        return value == null ? "" : value.toString();
    }

    private void validateDestination(Path destination) throws IOException {
        if (destination == null || destination.getParent() == null) {
            throw new IllegalArgumentException("Export destination must include a parent directory.");
        }
        Files.createDirectories(destination.getParent());
    }

    private void writeRow(Writer writer, String[] values) throws IOException {
        for (int index = 0; index < values.length; index++) {
            if (index > 0) {
                writer.write(',');
            }
            writer.write(escape(values[index]));
        }
        writer.write("\r\n");
    }

    private String escape(String value) {
        String text = value == null ? "" : value;
        if (text.indexOf(',') >= 0 || text.indexOf('"') >= 0 || text.indexOf('\r') >= 0 || text.indexOf('\n') >= 0) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    public enum ExportView {
        OUTCOME("V_OUTCOME_EXPORT", new String[] {"messageId", "recordIndex", "eventKey", "outcome", "reasonCode", "createdTs"}),
        STATE("V_STATE_EXPORT", new String[] {"eventKey", "workflowCode", "status", "closed", "versions", "lastModified"}),
        HOSPITAL("V_HOSPITAL_EXPORT", new String[] {"messageId", "recordIndex", "eventKey", "failureClass", "reasonCode", "caseState", "replayOutcome"});

        private final String tableName;
        private final String[] headers;

        ExportView(String tableName, String[] headers) {
            this.tableName = tableName;
            this.headers = headers;
        }

        public String tableName() {
            return tableName;
        }

        public String[] headers() {
            return headers.clone();
        }
    }
}
