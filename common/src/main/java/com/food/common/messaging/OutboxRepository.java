package com.food.common.messaging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/** Plain JDBC access to the outbox_events table that every producing service creates in its own database. */
@Repository
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true")
public class OutboxRepository {

    public record Row(long id, String topic, String key, String payload) {}

    private final JdbcTemplate jdbc;

    public OutboxRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(String topic, String key, String payload) {
        jdbc.update("insert into outbox_events (topic, message_key, payload, created_at) values (?, ?, ?, ?)",
                topic, key, payload, Timestamp.from(Instant.now()));
    }

    /** Locks a batch of unsent rows; SKIP LOCKED lets several app instances share the work without duplicates. */
    public List<Row> lockUnsent(int limit) {
        return jdbc.query("select id, topic, message_key, payload from outbox_events "
                        + "where sent_at is null order by id limit ? for update skip locked",
                (rs, i) -> new Row(rs.getLong("id"), rs.getString("topic"), rs.getString("message_key"), rs.getString("payload")),
                limit);
    }

    public void markSent(long id) {
        jdbc.update("update outbox_events set sent_at = ? where id = ?", Timestamp.from(Instant.now()), id);
    }

    public int deleteSentBefore(Instant cutoff) {
        return jdbc.update("delete from outbox_events where sent_at is not null and sent_at < ?", Timestamp.from(cutoff));
    }
}
