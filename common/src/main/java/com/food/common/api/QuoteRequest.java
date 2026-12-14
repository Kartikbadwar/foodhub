package com.food.common.api;

import java.util.List;

/** order-service asks restaurant-service: "can I order these items, and at what price?" */
public record QuoteRequest(List<Line> items) {
    public record Line(Long menuItemId, int quantity) {}
}
