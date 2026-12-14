package com.food.common.messaging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Transactional outbox: call publish(...) inside the same transaction that changes your data.
 * The event is stored in the database with the change; OutboxPublisher sends it to Kafka afterwards.
 * This avoids the "saved to the database but the Kafka send failed" problem (dual write).
 */
@Service
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true")
public class OutboxService {

    private final OutboxRepository repository;
    private final JsonMapper jsonMapper;

    public OutboxService(OutboxRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    public void publish(String topic, String key, Object event) {
        repository.insert(topic, key, jsonMapper.writeValueAsString(event));
    }
}
