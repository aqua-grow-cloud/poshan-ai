package com.poshanai.notification.internal;

import com.poshanai.platform.Ids;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Remembers which message went to whom. Plain SQL because JPA has no atomic insert-if-absent. */
@Component
@RequiredArgsConstructor
public class MessageLog {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public boolean wasSent(String eventKey, String template, UUID recipient) {
        jdbcTemplate.update(
                "INSERT INTO notification.message (id, event_key, template, recipient_user_id, created_at)"
                        + " VALUES (?, ?, ?, ?, ?) ON CONFLICT ON CONSTRAINT message_once DO NOTHING",
                Ids.newId(),
                eventKey,
                template,
                recipient,
                Timestamp.from(clock.instant()));
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT sent_at IS NOT NULL FROM notification.message"
                        + " WHERE event_key = ? AND template = ? AND recipient_user_id = ?",
                Boolean.class,
                eventKey,
                template,
                recipient));
    }

    public void markSent(String eventKey, String template, UUID recipient) {
        jdbcTemplate.update(
                "UPDATE notification.message SET sent_at = ?"
                        + " WHERE event_key = ? AND template = ? AND recipient_user_id = ?",
                Timestamp.from(clock.instant()),
                eventKey,
                template,
                recipient);
    }
}
