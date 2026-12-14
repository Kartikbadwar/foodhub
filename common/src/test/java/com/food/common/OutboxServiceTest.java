package com.food.common;

import com.food.common.events.PaymentEvent;
import com.food.common.messaging.OutboxRepository;
import com.food.common.messaging.OutboxService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OutboxServiceTest {

    @Test
    void publishStoresTheEventAsJsonInTheOutboxTable() {
        OutboxRepository repository = mock(OutboxRepository.class);
        OutboxService service = new OutboxService(repository, JsonMapper.builder().build());
        PaymentEvent event = PaymentEvent.of(PaymentEvent.SUCCEEDED, 42L, 7L, "a@b.com", new BigDecimal("499.00"), "tx-1", null);

        service.publish("payment-events", "42", event);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repository).insert(eq("payment-events"), eq("42"), json.capture());
        assertTrue(json.getValue().contains("PAYMENT_SUCCEEDED"));
        assertTrue(json.getValue().contains("\"orderId\":42"));
    }
}
