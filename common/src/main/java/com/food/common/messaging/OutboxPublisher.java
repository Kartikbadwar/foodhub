package com.food.common.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Sends stored events to Kafka in order. At-least-once: consumers must ignore duplicates. */
@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true")
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository repository;
    private final KafkaTemplate<String, String> kafka;

    public OutboxPublisher(OutboxRepository repository, KafkaTemplate<String, String> kafka) {
        this.repository = repository;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:1000}")
    @Transactional
    public void publishPending() {
        List<OutboxRepository.Row> rows = repository.lockUnsent(50);
        for (OutboxRepository.Row row : rows) {
            try {
                kafka.send(row.topic(), row.key(), row.payload()).get(5, TimeUnit.SECONDS);
                repository.markSent(row.id());
            } catch (Exception e) {
                log.warn("Kafka send failed for outbox event {}, will retry: {}", row.id(), e.getMessage());
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                break; // keep the order: do not send later events before this one
            }
        }
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void deleteOldSentEvents() {
        int deleted = repository.deleteSentBefore(Instant.now().minus(7, ChronoUnit.DAYS));
        if (deleted > 0) log.info("Deleted {} old outbox event(s)", deleted);
    }
}
