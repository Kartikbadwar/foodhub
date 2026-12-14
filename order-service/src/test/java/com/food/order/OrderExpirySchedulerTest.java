package com.food.order;

import com.food.order.repository.OrderRepository;
import com.food.order.scheduler.OrderExpiryScheduler;
import com.food.order.service.OrderService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderExpirySchedulerTest {

    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderService service = mock(OrderService.class);
    private final OrderExpiryScheduler scheduler = new OrderExpiryScheduler(repository, service);

    @Test
    void expiresEveryOverdueOrderAndKeepsGoingAfterAFailure() {
        when(repository.findExpiredIds(any(), any(Instant.class))).thenReturn(List.of(1L, 2L, 3L));
        when(service.expireIfUnpaid(1L)).thenReturn(true);
        when(service.expireIfUnpaid(2L)).thenThrow(new IllegalStateException("boom"));
        when(service.expireIfUnpaid(3L)).thenReturn(true);

        scheduler.cancelUnpaidOrders();

        verify(service, times(3)).expireIfUnpaid(anyLong());
    }

    @Test
    void doesNothingWhenNoOrderIsOverdue() {
        when(repository.findExpiredIds(any(), any(Instant.class))).thenReturn(List.of());

        scheduler.cancelUnpaidOrders();

        verify(service, never()).expireIfUnpaid(anyLong());
    }
}
