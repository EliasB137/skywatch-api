package org.skywatch.skywatchapi.notifications;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class OutboxWorker {

    private final JdbcTemplate jdbc; // talks to the database
    private final Map<NotificationChannel, NotificationSender> senders;// delivery of message
    private final NotificationProperties props;// holds the settings

    // these are to keep track of everything
    private final Counter sent;
    private final Counter failed;
    private final Counter dead;

    public OutboxWorker(JdbcTemplate jdbc, List<NotificationSender> senders, NotificationProperties props, MeterRegistry registry) {
        this.jdbc = jdbc;
        this.senders = senders.stream().collect(Collectors.toMap(NotificationSender::channel, Function.identity()));
        this.props = props;

        this.sent = registry.counter("skywatch_notifications_sent_total");
        this.failed = registry.counter("skywatch_notifications_failed_total");
        this.dead = registry.counter("skywatch_notifications_dead_total");
    }

    @Scheduled(fixedDelayString = "PT5S") // this tells spring boot to run the method automatically 5 secs
    public void drain() {
        List<OutboxRow> batch = jdbc.query("""
        select id, channel, payload, attempts
        from notification_outbox
        where status = 'PENDING'
          and next_attempt_at <= now()
        order by id
        limit ?
        """, (rs, rowNum) -> map(rs), props.batchSize());

        for (OutboxRow r : batch) {
            try {
                NotificationSender sender = senders.get(r.channel());
                if (sender == null) {
                    throw new IllegalStateException("No sender registered for channel " + r.channel());
                }
                sender.send(r.payload());

                jdbc.update("""
            update notification_outbox
            set status='SENT', sent_at=now()
            where id=?
            """, r.id());

                sent.increment();
            } catch (Exception ex) {
                failed.increment();
                handleFailure(r, ex);
            }
        }
    }

    private void handleFailure(OutboxRow r, Exception ex) {
        int nextAttempts = r.attempts() + 1;

        if (nextAttempts >= props.maxAttempts()) {
            jdbc.update("""
          update notification_outbox
          set status='DEAD', attempts=?, last_error=?
          where id=?
          """, nextAttempts, truncate(ex.toString()), r.id());

            dead.increment();
            return;
        }

        long backoffSeconds = (long) props.baseBackoffSeconds() * nextAttempts; // linear backoff for now
        jdbc.update("""
        update notification_outbox
        set attempts=?,
            next_attempt_at=?::timestamptz + (? || ' seconds')::interval,
            last_error=?
        where id=?
        """, nextAttempts, Instant.now().toString(), backoffSeconds, truncate(ex.toString()), r.id());
    }

    private String truncate(String s) {
        if (s == null) return null;
        return s.length() <= 2000 ? s : s.substring(0, 2000);
    }

    private OutboxRow map(ResultSet rs) throws java.sql.SQLException {
        return new OutboxRow(
                rs.getLong("id"),
                NotificationChannel.valueOf(rs.getString("channel")),
                rs.getString("payload"),
                rs.getInt("attempts")
        );
    }

    private record OutboxRow(long id, NotificationChannel channel, String payload, int attempts) {}
}


// breaking down a jdpb query in order to better understand how everyting works :
// the """ before text blocks before we had to use + in order to write sql on multiple lines
// """ allows to write sql exactly as it look in the database

// the limit ? is for felxibility
// props.barchSize() this is the value that plugs into the ???

/*
 * --- ARCHITECTURAL SUMMARY: THE TRANSACTIONAL OUTBOX WORKER ---
 *
 * PURPOSE:
 * This class ensures that no notification is ever lost, even if the external
 * Webhook/API is down. It decouples the "Alert Detection" from "Alert Delivery."
 *
 * HOW IT WORKS:
 * 1. SCHEDULING: Every 5 seconds (@Scheduled), this worker "drains" the outbox.
 * 2. BATCHING: It pulls a small list (batch) of PENDING messages from PostgreSQL
 * using a Parameterized Query and a Lambda Mapper to convert rows into Java objects.
 * 3. AT-LEAST-ONCE DELIVERY: It attempts to send the JSON payload via WebhookSender.
 * - If SUCCESS: The row is marked 'SENT' and timestamped.
 * - If FAILURE: The system increments the 'attempts' counter and calculates
 * a 'Linear Backoff' (waiting longer after each failure).
 * 4. SAFETY NET: If a message fails more than the 'maxAttempts' (e.g., 8 times),
 * it is marked 'DEAD'. This prevents the system from retrying broken data forever
 * while allowing us to inspect the 'last_error' for debugging.
 * 5. MONITORING: It uses Micrometer Counters (sent, failed, dead) to provide
 * real-time metrics via Spring Actuator.
 */

/*
 * --- DEEP DIVE: THE JDBC QUERY & MAPPING LOGIC ---
 *
 * The 'jdbc.query' method used in the drain() function is a powerful tool
 * that bridges the gap between PostgreSQL (Tables) and Java (Objects).
 *
 * 1. THE TEXT BLOCK ("""):
 * Allows us to write multi-line SQL that is easy to read and maintain
 * without messy string concatenations (+).
 *
 * 2. THE PARAMETERIZED QUERY (limit ?):
 * The '?' acts as a secure placeholder. By passing 'props.batchSize()' at the end,
 * we fill that hole safely. This prevents SQL Injection attacks and keeps
 * the batch size configurable without changing the code.
 *
 * 3. THE LAMBDA MAPPER ((rs, rowNum) -> map(rs)):
 * This is a "Translation Instruction."
 * - 'rs' (ResultSet) represents the raw data row coming from the database.
 * - 'rowNum' is the index of the row (which we ignore here).
 * - '-> map(rs)' tells Spring: "For every row the database finds, run my
 * helper method to extract the columns (id, payload, attempts) and
 * build a new Java 'OutboxRow' object."
 *
 * 4. THE RESULT:
 * Spring handles the heavy lifting of looping through the database results
 * and returns a clean 'List<OutboxRow>' that our Java code can easily loop over.
 */
