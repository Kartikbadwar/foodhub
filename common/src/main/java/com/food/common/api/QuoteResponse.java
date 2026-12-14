package com.food.common.api;

import java.math.BigDecimal;
import java.util.List;

public record QuoteResponse(Long restaurantId, String restaurantName, Long ownerId, List<Item> items) {
    public record Item(Long menuItemId, String name, BigDecimal unitPrice, int quantity) {}
}
