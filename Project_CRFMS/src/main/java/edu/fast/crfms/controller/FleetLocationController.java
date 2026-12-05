package edu.fast.crfms.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api")
public class FleetLocationController {
    private final JdbcTemplate jdbc;

    public FleetLocationController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/drivers/location")
    @PreAuthorize("hasRole('DRIVER')")
    @Transactional
    public Map<String, Object> updateLocation(@AuthenticationPrincipal UserDetails principal,
                                              @Valid @RequestBody LocationUpdate update) {
        long driverId = userId(principal);
        List<Map<String, Object>> trips = jdbc.queryForList("""
                SELECT id,vehicle_id FROM booking
                WHERE driver_id=? AND status='PICKED_UP'
                ORDER BY pickup_at DESC
                """, driverId);
        if (trips.isEmpty()) {
            throw new ResponseStatusException(CONFLICT, "Location sharing is available during an active trip");
        }
        Map<String, Object> trip = trips.get(0);
        long bookingId = ((Number) trip.get("id")).longValue();
        long vehicleId = ((Number) trip.get("vehicle_id")).longValue();
        int updated = jdbc.update("""
                UPDATE vehicle_location SET booking_id=?,driver_id=?,latitude=?,longitude=?,speed_kmh=?,
                    updated_at=CURRENT_TIMESTAMP WHERE vehicle_id=?
                """, bookingId, driverId, update.latitude(), update.longitude(), update.speedKmh(), vehicleId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO vehicle_location(vehicle_id,booking_id,driver_id,latitude,longitude,speed_kmh)
                    VALUES (?,?,?,?,?,?)
                    """, vehicleId, bookingId, driverId, update.latitude(), update.longitude(), update.speedKmh());
        }
        return Map.of("vehicleId", vehicleId, "bookingId", bookingId, "updated", true);
    }

    @GetMapping("/fleet/locations")
    @PreAuthorize("hasAnyRole('FLEET_MANAGER','ADMIN')")
    public List<Map<String, Object>> locations() {
        return jdbc.queryForList("""
                SELECT v.id vehicle_id,v.registration_no,v.make,v.model,v.status,b.name branch_name,
                       l.booking_id,l.latitude,l.longitude,l.speed_kmh,l.updated_at
                FROM vehicle v JOIN branch b ON b.id=v.branch_id
                LEFT JOIN vehicle_location l ON l.vehicle_id=v.id
                WHERE v.enabled=TRUE ORDER BY v.registration_no
                """);
    }

    private long userId(UserDetails principal) {
        Long id = jdbc.query("SELECT id FROM app_user WHERE LOWER(email)=LOWER(?)",
                (result, row) -> result.getLong(1), principal.getUsername())
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Account was not found"));
        return id;
    }

    public record LocationUpdate(
            @NotNull @DecimalMin(value = "-90.0") @DecimalMax(value = "90.0") java.math.BigDecimal latitude,
            @NotNull @DecimalMin(value = "-180.0") @DecimalMax(value = "180.0") java.math.BigDecimal longitude,
            @PositiveOrZero java.math.BigDecimal speedKmh) {}
}
