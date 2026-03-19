package org.skywatch.skywatchapi.notifications;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class OutboxWriter {

    private static final Logger log = LoggerFactory.getLogger(OutboxWriter.class);

    private final JdbcTemplate jdbc;
    private final NotificationProperties props;

    public OutboxWriter(JdbcTemplate jdbc, NotificationProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    public void enqueue(long alertEventId, String payload) {
        var channels = props.enabledChannels();
        if (channels.isEmpty()) {
            log.info("No notification channels configured; skipping outbox enqueue for alertEventId={}", alertEventId);
            return;
        }

        for (NotificationChannel channel : channels) {
            jdbc.update("""
            insert into notification_outbox(alert_event_id, channel, payload)
            values (?, ?, ?)
            on conflict (alert_event_id, channel) do nothing
            """, alertEventId, channel.name(), payload);
        }
    }
}

// JDBC template instead of jpa repositories because it it faster for simple insert commands
// on conflict sql script prevents idempotency
