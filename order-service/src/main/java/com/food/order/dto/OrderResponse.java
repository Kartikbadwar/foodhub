package com.food.order.dto;

import com.food.order.entity.CustomerOrder;
import com.food.order.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, Long restaurantId, String restaurantName, OrderStatus status, BigDecimal totalAmount,
                            String deliveryAddress, String cancelReason, Instant createdAt, Instant paymentDeadline,
                            List<Item> items) {

    public record Item(Long menuItemId, String name, BigDecimal unitPrice, int quantity) {}

    public static OrderResponse from(CustomerOrder o) {
        return new OrderResponse(o.getId(), o.getRestaurantId(), o.getRestaurantName(), o.getStatus(), o.getTotalAmount(),
                o.getDeliveryAddress(), o.getCancelReason(), o.getCreatedAt(), o.getPaymentDeadline(),
                o.getItems().stream().map(i -> new Item(i.getMenuItemId(), i.getItemName(), i.getUnitPrice(), i.getQuantity())).toList());
    }
}
