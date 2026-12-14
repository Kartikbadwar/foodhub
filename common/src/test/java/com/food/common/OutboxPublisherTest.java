package com.food.common;

import com.food.common.messaging.OutboxPublisher;
import com.food.common.messaging.OutboxRepository;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class OutboxPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final OutboxRepository repository = mock(OutboxRepository.class);
    private final OutboxPublisher publisher = new OutboxPublisher(repository, kafka);

    private OutboxRepository.Row row(long id) {
        return new OutboxRepository.Row(id, "order-events", "key-" + id, "{\"id\":" + id + "}");
    }

    @Test
    void sendsEveryPendingEventAndMarksItSent() {
        when(repository.lockUnsent(50)).thenReturn(List.of(row(1), row(2)));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));

        publisher.publishPending();

        verify(repository).markSent(1L);
        verify(repository).markSent(2L);
    }

    @Test
    void stopsAtTheFirstFailureToKeepTheOrder() {
        when(repository.lockUnsent(50)).thenReturn(List.of(row(1), row(2), row(3)));
        when(kafka.send("order-events", "key-1", "{\"id\":1}"))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));
        when(kafka.send("order-events", "key-2", "{\"id\":2}"))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

        publisher.publishPending();

        verify(repository).markSent(1L);
        verify(repository, never()).markSent(2L);
        verify(repository, never()).markSent(3L);
        verify(kafka, never()).send("order-events", "key-3", "{\"id\":3}");
    }

    @Test
    void doesNothingWhenThereAreNoEvents() {
        when(repository.lockUnsent(50)).thenReturn(List.of());
        publisher.publishPending();
        verify(repository, never()).markSent(anyLong());
        verifyNoInteractions(kafka);
    }

    private static String anyString() { return org.mockito.ArgumentMatchers.anyString(); }
}
