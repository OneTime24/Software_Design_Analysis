package edu.fast.crfms.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class InAppNotificationService implements NotificationService {
    private final JdbcTemplate jdbc;

    public InAppNotificationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void send(long userId, String message) {
        jdbc.update("INSERT INTO notification(user_id, message) VALUES (?, ?)", userId, message);
    }
}
