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
