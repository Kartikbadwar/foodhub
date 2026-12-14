package com.food.restaurant.controller;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.restaurant.service.RestaurantService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** Service-to-service only: the gateway does not route /internal/**, and the internal token is required. */
@RestController
@RequestMapping("/internal/restaurants")
@RequiredArgsConstructor
public class InternalQuoteController {

    private final RestaurantService service;

    @PostMapping("/{id}/quote")
    public QuoteResponse quote(@PathVariable Long id, @RequestBody QuoteRequest request) {
        return service.quote(id, request);
    }
}
