package edu.fast.crfms.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:crfms-integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
class InspectionAndCrudValidationTest {
    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    private long bookingId;

    @BeforeEach
    void createConfirmedBooking() {
        long vehicleId = jdbc.queryForObject(
                "SELECT id FROM vehicle WHERE registration_no='LEA-101'", Long.class);
        LocalDateTime pickup = LocalDateTime.now().plusDays(1);
        LocalDateTime returning = pickup.plusDays(1);
        jdbc.update("""
                INSERT INTO booking(customer_id,vehicle_id,pickup_branch_id,return_branch_id,pickup_at,return_at,
                                    drive_type,status,deposit,agreement_signed)
                SELECT id,?,?,?,? ,?,'SELF_DRIVE','CONFIRMED',5000,TRUE
                FROM app_user WHERE email='customer@driveeasy.pk'
                """, vehicleId, 1, 1, Timestamp.valueOf(pickup), Timestamp.valueOf(returning));
        bookingId = jdbc.queryForObject("SELECT MAX(id) FROM booking", Long.class);
    }

    @AfterEach
    void removeBooking() {
        jdbc.update("DELETE FROM booking WHERE id=?", bookingId);
    }

    @Test
    void pickupInspectionRequiresAtLeastOnePhoto() {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("fuelLevel", "100");
        form.add("odometer", "24100");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        var response = rest.withBasicAuth("staff@driveeasy.pk", "DriveEasy123!")
                .postForEntity("/api/bookings/{id}/pickup", new HttpEntity<>(form, headers),
                        String.class, bookingId);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("condition photo is required");
    }

    @Test
    void pickupInspectionCannotMoveOdometerBackwards() {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("fuelLevel", "100");
        form.add("odometer", "23999");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        var response = rest.withBasicAuth("staff@driveeasy.pk", "DriveEasy123!")
                .postForEntity("/api/bookings/{id}/pickup", new HttpEntity<>(form, headers),
                        String.class, bookingId);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("cannot be lower than the vehicle's recorded mileage");
    }

    @Test
    void adminUpdatesOfMissingRecordsReturnNotFound() {
        Map<String, Object> vehicle = Map.of(
                "registrationNo", "QA-MISSING",
                "make", "QA",
                "model", "Missing",
                "category", "SEDAN",
                "branchId", 1,
                "dailyRate", 6000,
                "transmission", "MANUAL",
                "mileage", 0);

        var response = rest.withBasicAuth("admin@driveeasy.pk", "DriveEasy123!")
                .exchange("/api/vehicles/{id}", HttpMethod.PUT, new HttpEntity<>(vehicle),
                        String.class, Long.MAX_VALUE);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }
}
