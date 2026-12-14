package com.food.order.client;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;

/** What order-service needs from restaurant-service. An interface so the business logic can be tested without HTTP. */
public interface RestaurantGateway {

    /**
     * @throws com.food.common.exception.ConflictException        restaurant closed or an item is unavailable
     * @throws com.food.common.exception.ResourceNotFoundException unknown restaurant
     * @throws com.food.common.exception.ServiceUnavailableException restaurant-service is down or too slow
     */
    QuoteResponse quote(Long restaurantId, QuoteRequest request);
}
