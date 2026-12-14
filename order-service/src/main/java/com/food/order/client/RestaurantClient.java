package com.food.order.client;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** Declarative HTTP client (Spring's replacement for Feign). "restaurant-service" is resolved through Eureka. */
@HttpExchange
public interface RestaurantClient {

    @PostExchange("/internal/restaurants/{id}/quote")
    QuoteResponse quote(@PathVariable("id") Long restaurantId, @RequestBody QuoteRequest request);
}
