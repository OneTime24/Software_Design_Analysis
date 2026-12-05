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
        jdbc.update("DELETE FROM vehicle_location WHERE booking_id=?", bookingId);
        jdbc.update("DELETE FROM booking WHERE id=?", bookingId);
        jdbc.update("""
                UPDATE app_user SET failed_login_attempts=0,locked_until=NULL
                WHERE email='customer@driveeasy.pk'
                """);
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

    @Test
    void fleetManagerDashboardLoadsAllOverviewMetrics() {
        var response = rest.withBasicAuth("fleet@driveeasy.pk", "DriveEasy123!")
                .getForEntity("/api/dashboard", Map.class);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody())
                .containsKeys("role", "revenue", "activeRentals", "lateRentals", "vehicles",
                        "pendingMaintenance", "revenueByBranch", "popularVehicles");
        assertThat(response.getBody().get("role")).isEqualTo("FLEET_MANAGER");
    }

    @Test
    void carIllustrationsAreServedWithoutAuthentication() {
        var response = rest.getForEntity("/images/cars/suv.svg", String.class);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).contains("<svg");
    }

    @Test
    void driverCanShareTripLocationAndFleetManagerCanViewIt() {
        jdbc.update("""
                UPDATE booking SET status='PICKED_UP',
                    driver_id=(SELECT id FROM app_user WHERE email='driver@driveeasy.pk')
                WHERE id=?
                """, bookingId);
        Map<String, Object> position = Map.of(
                "latitude", 31.5204,
                "longitude", 74.3587,
                "speedKmh", 24.5);

        var update = rest.withBasicAuth("driver@driveeasy.pk", "DriveEasy123!")
                .postForEntity("/api/drivers/location", position, Map.class);
        var locations = rest.withBasicAuth("fleet@driveeasy.pk", "DriveEasy123!")
                .getForEntity("/api/fleet/locations", String.class);
        var forbidden = rest.withBasicAuth("customer@driveeasy.pk", "DriveEasy123!")
                .getForEntity("/api/fleet/locations", String.class);

        assertThat(update.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(jdbc.queryForObject("SELECT latitude FROM vehicle_location WHERE booking_id=?",
                java.math.BigDecimal.class, bookingId)).isEqualByComparingTo("31.5204");
        assertThat(locations.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(locations.getBody()).contains("LEA-101", "31.520400");
        assertThat(forbidden.getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void loginLocksAccountAfterFiveIncorrectPasswords() {
        Map<String, String> credentials = Map.of(
                "email", "customer@driveeasy.pk",
                "password", "incorrect-password");

        for (int attempt = 0; attempt < 5; attempt++) {
            var response = rest.postForEntity("/api/auth/login", credentials, String.class);
            assertThat(response.getStatusCode().value()).isEqualTo(401);
        }

        var lockedResponse = rest.postForEntity("/api/auth/login", credentials, String.class);

        assertThat(lockedResponse.getStatusCode().value()).isEqualTo(423);
        assertThat(jdbc.queryForObject("""
                SELECT failed_login_attempts FROM app_user WHERE email='customer@driveeasy.pk'
                """, Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("""
                SELECT locked_until IS NOT NULL FROM app_user WHERE email='customer@driveeasy.pk'
                """, Boolean.class)).isTrue();
    }
}
