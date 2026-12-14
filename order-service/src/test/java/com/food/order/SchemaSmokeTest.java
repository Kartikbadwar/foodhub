package com.food.order;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Starts the real application context against H2. It fails if a Flyway migration is broken or an entity
 * does not match the migrated schema (Hibernate "validate").
 */
@SpringBootTest(classes = OrderServiceApplication.class, properties = {
        "spring.cloud.config.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@ActiveProfiles("test")
class SchemaSmokeTest {

    @Test
    void contextStartsAndSchemaMatchesEntities() {
    }
}
