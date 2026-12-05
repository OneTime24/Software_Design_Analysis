package edu.fast.crfms.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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
        try (ZipFile zip = new ZipFile(backup.toFile())) {
            assertThat(zip.getEntry("schema.sql")).isNotNull();
            var data = zip.getInputStream(zip.getEntry("database.sql"));
            String sql = new String(data.readAllBytes(), StandardCharsets.UTF_8);
            data.close();
            assertThat(sql).contains("INSERT INTO", "ALTER TABLE", "vehicle_location");
        }
    }
}
