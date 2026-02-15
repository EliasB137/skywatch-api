package org.skywatch.skywatchapi.notifications;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class OutboxWriter {

    private final JdbcTemplate jdbc;

    public OutboxWriter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void enqueue(long alertEventId, String payload) {
        jdbc.update("""
        insert into notification_outbox(alert_event_id, channel, payload)
        values (?, 'WEBHOOK', ?)
        on conflict (alert_event_id) do nothing
        """, alertEventId, payload);
    }
}

// JDBC template instead of jpa repositories because it it faster for simple insert commands
// on conflict sql script prevents idempotency