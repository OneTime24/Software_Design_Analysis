package edu.fast.crfms.service;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.stream.Stream;
import java.util.UUID;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:crfms-integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
class DatabaseBackupServiceTest {
    @Autowired
    private DatabaseBackupService backups;

    @TempDir
    Path temporaryDirectory;

    @Test
    void createsPortableDatabaseArchive() throws Exception {
        Path backup = backups.createBackup(temporaryDirectory);

        assertThat(backup).exists();
        String sql;
        try (ZipFile zip = new ZipFile(backup.toFile())) {
            assertThat(zip.getEntry("schema.sql")).isNotNull();
            try (var data = zip.getInputStream(zip.getEntry("database.sql"))) {
                sql = new String(data.readAllBytes(), StandardCharsets.UTF_8);
            }
            assertThat(sql).contains("INSERT INTO", "ALTER TABLE", "vehicle_location",
                    "INSERT INTO \"vehicle_category\"", "'ECONOMY'");
        }

        String restoreUrl = "jdbc:h2:mem:restore-" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (Connection restored = DriverManager.getConnection(restoreUrl, "sa", "")) {
            ScriptUtils.executeSqlScript(restored, new ClassPathResource("schema.sql"));
            ScriptUtils.executeSqlScript(restored,
                    new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));
            try (var statement = restored.createStatement();
                 var rows = statement.executeQuery("""
                         SELECT daily_multiplier,daily_addon FROM vehicle_category
                         WHERE category='ECONOMY'
                         """)) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getBigDecimal("daily_multiplier")).isEqualByComparingTo("1.000");
                assertThat(rows.getBigDecimal("daily_addon")).isEqualByComparingTo("0.00");
            }
        }
    }

    @Test
    void retentionDoesNotDeleteUnrelatedZipFiles() throws Exception {
        for (int index = 0; index < 15; index++) {
            Files.createFile(temporaryDirectory.resolve(
                    "driveeasy-20250101-%06d.zip".formatted(index)));
        }
        Path unrelatedArchive = Files.createFile(temporaryDirectory.resolve("customer-export.zip"));
        Path manuallyNamedArchive = Files.createFile(temporaryDirectory.resolve("driveeasy-manual-export.zip"));

        backups.createBackup(temporaryDirectory);

        assertThat(unrelatedArchive).exists();
        assertThat(manuallyNamedArchive).exists();
        try (Stream<Path> files = Files.list(temporaryDirectory)) {
            assertThat(files.filter(path -> {
                String name = path.getFileName().toString();
                return name.matches("driveeasy-\\d{8}-\\d{6}\\.zip");
            })).hasSize(14);
        }
    }
}
