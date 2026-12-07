package edu.fast.crfms.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Component
public class DatabaseBackupService {
    private static final Logger log = LoggerFactory.getLogger(DatabaseBackupService.class);
    private static final List<String> TABLES = List.of(
            "app_user", "branch", "vehicle_category", "vehicle", "customer_document", "booking", "inspection", "invoice",
            "payment", "maintenance", "notification", "feedback", "complaint", "vehicle_location");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Pattern BACKUP_FILENAME = Pattern.compile("driveeasy-\\d{8}-\\d{6}\\.zip");

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final Path backupDirectory;
    private final Path documentDirectory;

    public DatabaseBackupService(
            JdbcTemplate jdbc,
            DataSource dataSource,
            @Value("${driveeasy.backup-directory:data/backups}") String backupDirectory,
            @Value("${driveeasy.document-directory:data/private-documents}") String documentDirectory) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
        this.backupDirectory = Path.of(backupDirectory);
        this.documentDirectory = Path.of(documentDirectory);
    }

    @Scheduled(cron = "0 0 2 * * *")
    public void createNightlyBackup() {
        Path backup = createBackup(backupDirectory);
        log.info("Database backup created: {}", backup);
    }

    public Path createBackup(Path outputDirectory) {
        Path completed = outputDirectory.resolve("driveeasy-" + LocalDateTime.now().format(FILE_TIME) + ".zip");
        Path temporary = completed.resolveSibling(completed.getFileName() + ".tmp");
        try {
            Files.createDirectories(outputDirectory);
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
                zip.putNextEntry(new ZipEntry("schema.sql"));
                try (var schema = new ClassPathResource("schema.sql").getInputStream()) {
                    schema.transferTo(zip);
                }
                zip.closeEntry();

                zip.putNextEntry(new ZipEntry("database.sql"));
                zip.write(createSqlBackup().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();

                if (Files.isDirectory(documentDirectory)) {
                    try (Stream<Path> files = Files.walk(documentDirectory)) {
                        for (Path file : files.filter(Files::isRegularFile).toList()) {
                            String relative = documentDirectory.relativize(file).toString().replace('\\', '/');
                            zip.putNextEntry(new ZipEntry("private-documents/" + relative));
                            Files.copy(file, zip);
                            zip.closeEntry();
                        }
                    }
                }
            }
            moveIntoPlace(temporary, completed);
            removeOldBackups(outputDirectory);
            return completed;
        } catch (IOException | SQLException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw new IllegalStateException("Could not create the nightly database backup", exception);
        }
    }

    private String createSqlBackup() throws SQLException {
        StringBuilder sql = new StringBuilder("-- DriveEasy data snapshot; restore using the included schema first.\n");
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            String quote = metadata.getIdentifierQuoteString().trim();
            Map<String, String> tableNames = tableNames(metadata, connection);
            List<String> presentTables = TABLES.stream()
                    .filter(tableNames::containsKey)
                    .map(tableNames::get)
                    .toList();

            sql.append("BEGIN;\n");
            for (int i = presentTables.size() - 1; i >= 0; i--) {
                sql.append("DELETE FROM ").append(identifier(quote, presentTables.get(i))).append(";\n");
            }
            for (String table : presentTables) {
                appendTableRows(connection, metadata, quote, table, sql);
            }
            appendIdentityResets(connection, metadata, quote, presentTables, sql);
            sql.append("COMMIT;\n");
        }
        return sql.toString();
    }

    private Map<String, String> tableNames(DatabaseMetaData metadata, Connection connection) throws SQLException {
        Map<String, String> result = new LinkedHashMap<>();
        try (ResultSet tables = metadata.getTables(connection.getCatalog(), null, "%", new String[]{"TABLE"})) {
            while (tables.next()) {
                String name = tables.getString("TABLE_NAME");
                String schema = tables.getString("TABLE_SCHEM");
                if (schema == null || !schema.toLowerCase(Locale.ROOT).startsWith("information_schema")) {
                    result.put(name.toLowerCase(Locale.ROOT), name);
                }
            }
        }
        return result;
    }

    private void appendTableRows(Connection connection, DatabaseMetaData metadata, String quote,
                                 String table, StringBuilder sql) throws SQLException {
        List<String> columns = new ArrayList<>();
        try (ResultSet result = metadata.getColumns(connection.getCatalog(), null, table, "%")) {
            while (result.next()) columns.add(result.getString("COLUMN_NAME"));
        }
        if (columns.isEmpty()) return;

        String tableIdentifier = identifier(quote, table);
        String columnList = columns.stream().map(column -> identifier(quote, column))
                .reduce((left, right) -> left + "," + right).orElseThrow();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT * FROM " + tableIdentifier)) {
            while (rows.next()) {
                sql.append("INSERT INTO ").append(tableIdentifier).append(" (").append(columnList).append(") VALUES (");
                for (int index = 0; index < columns.size(); index++) {
                    if (index > 0) sql.append(',');
                    sql.append(sqlValue(rows.getObject(columns.get(index))));
                }
                sql.append(");\n");
            }
        }
    }

    private void appendIdentityResets(Connection connection, DatabaseMetaData metadata, String quote,
                                      List<String> tables, StringBuilder sql) throws SQLException {
        String product = metadata.getDatabaseProductName().toLowerCase(Locale.ROOT);
        for (String table : tables) {
            try (ResultSet columns = metadata.getColumns(connection.getCatalog(), null, table, "id")) {
                if (!columns.next()) continue;
            }
            String tableIdentifier = identifier(quote, table);
            Long maxId = jdbc.queryForObject("SELECT MAX(id) FROM " + tableIdentifier, Long.class);
            long nextId = maxId == null ? 1 : maxId + 1;
            if (product.contains("postgresql")) {
                sql.append("SELECT setval(pg_get_serial_sequence('")
                        .append(tableIdentifier.replace("'", "''"))
                        .append("','id'),").append(nextId).append(",")
                        .append(maxId != null).append(");\n");
            } else if (product.contains("h2")) {
                sql.append("ALTER TABLE ").append(tableIdentifier).append(" ALTER COLUMN ")
                        .append(identifier(quote, "id")).append(" RESTART WITH ").append(nextId).append(";\n");
            }
        }
    }

    private String identifier(String quote, String name) {
        if (quote.isEmpty()) return name;
        return quote + name.replace(quote, quote + quote) + quote;
    }

    private String sqlValue(Object value) {
        if (value == null) return "NULL";
        if (value instanceof Boolean bool) return bool ? "TRUE" : "FALSE";
        if (value instanceof Number) return value.toString();
        if (value instanceof byte[] bytes) return "X'" + HexFormat.of().formatHex(bytes) + "'";
        if (value instanceof Timestamp timestamp) {
            return "TIMESTAMP '" + timestamp.toLocalDateTime().toString().replace("'", "''") + "'";
        }
        if (value instanceof java.sql.Date date) return "DATE '" + date.toLocalDate() + "'";
        if (value instanceof LocalDate date) return "DATE '" + date + "'";
        if (value instanceof LocalDateTime dateTime) return "TIMESTAMP '" + dateTime + "'";
        return "'" + value.toString().replace("'", "''") + "'";
    }

    private void moveIntoPlace(Path temporary, Path completed) throws IOException {
        try {
            Files.move(temporary, completed, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, completed);
        }
    }

    private void removeOldBackups(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            List<Path> oldBackups = files.filter(path -> BACKUP_FILENAME.matcher(path.getFileName().toString()).matches())
                    .sorted((left, right) -> right.getFileName().toString().compareTo(left.getFileName().toString()))
                    .skip(14)
                    .toList();
            for (Path oldBackup : oldBackups) Files.deleteIfExists(oldBackup);
        }
    }
}
