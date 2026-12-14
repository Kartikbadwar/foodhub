package com.food.order.scheduler;

import com.food.order.entity.OrderStatus;
import com.food.order.repository.OrderRepository;
import com.food.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/** Cancels orders that were not paid in time. The cancellation event tells payment-service to close the payment. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpiryScheduler {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    @Scheduled(fixedDelayString = "${app.order.expiry-check-ms:30000}")
    public void cancelUnpaidOrders() {
        List<Long> ids = orderRepository.findExpiredIds(OrderStatus.PENDING_PAYMENT, Instant.now());
        int cancelled = 0;
        for (Long id : ids) {
            try {
                if (orderService.expireIfUnpaid(id)) cancelled++;
            } catch (Exception e) {
                log.error("Failed to expire order {}", id, e);
            }
        }
        if (cancelled > 0) log.info("Auto-cancelled {} unpaid order(s)", cancelled);
    }
}
