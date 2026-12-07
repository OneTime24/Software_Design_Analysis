package edu.fast.crfms.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
public class RentalReminderScheduler {
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;

    public RentalReminderScheduler(JdbcTemplate jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelay = 300_000, initialDelay = 30_000)
    public void notifyUpcomingRentals() {
        List<Map<String, Object>> bookings = jdbc.queryForList("""
                SELECT id,customer_id,pickup_at,return_at,status FROM booking
                WHERE status IN ('CONFIRMED','PICKED_UP')
                """);
        LocalDateTime now = LocalDateTime.now();
        for (Map<String, Object> booking : bookings) {
            long id = ((Number) booking.get("id")).longValue();
            long userId = ((Number) booking.get("customer_id")).longValue();
            LocalDateTime pickupAt = ((java.sql.Timestamp) booking.get("pickup_at")).toLocalDateTime();
            LocalDateTime returnAt = ((java.sql.Timestamp) booking.get("return_at")).toLocalDateTime();
            if ("CONFIRMED".equals(booking.get("status")) && isWithin(now, pickupAt, 24)) {
                sendOnce(userId, "Pickup reminder for booking #" + id + ".");
            }
            if ("PICKED_UP".equals(booking.get("status")) && isWithin(now, returnAt, 12)) {
                sendOnce(userId, "Return reminder for booking #" + id + ".");
            }
            if ("PICKED_UP".equals(booking.get("status")) && returnAt.isBefore(now)) {
                sendOnce(userId, "Late return alert: booking #" + id + " is past its return time.");
            }
        }
        notifyMaintenanceDue();
    }

    private void notifyMaintenanceDue() {
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT m.id,m.vehicle_id,v.registration_no,m.description
                FROM maintenance m JOIN vehicle v ON v.id=m.vehicle_id
                WHERE m.status='SCHEDULED' AND
                    ((m.due_date IS NOT NULL AND m.due_date<=CURRENT_DATE+7)
                     OR (m.due_km IS NOT NULL AND m.due_km<=v.mileage+1000))
                """);
        List<Long> managers = jdbc.queryForList("""
                SELECT id FROM app_user WHERE role IN ('ADMIN','FLEET_MANAGER') AND status='ACTIVE'
                """, Long.class);
        for (Map<String, Object> record : records) {
            long maintenanceId = ((Number) record.get("id")).longValue();
            String message = "Maintenance due for " + record.get("registration_no") + ": "
                    + record.get("description") + " (service #" + maintenanceId + ").";
            for (long managerId : managers) sendOnce(managerId, message);
        }
    }

    private boolean isWithin(LocalDateTime now, LocalDateTime event, long hours) {
        Duration remaining = Duration.between(now, event);
        return !remaining.isNegative() && remaining.toHours() <= hours;
    }

    private void sendOnce(long userId, String message) {
        Integer sent = jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification WHERE user_id=? AND message=?
                """, Integer.class, userId, message);
        if (sent == 0) notifications.send(userId, message);
    }
}
