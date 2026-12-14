package com.food.order.controller;

import com.food.common.web.CurrentUser;
import com.food.common.web.PageResult;
import com.food.order.dto.CreateOrderRequest;
import com.food.order.dto.OrderResponse;
import com.food.order.entity.OrderStatus;
import com.food.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;

    @PostMapping("/api/v1/orders")
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(CurrentUser.get(), req));
    }

    @GetMapping("/api/v1/orders")
    public PageResult<OrderResponse> mine(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return service.mine(CurrentUser.get(), page, size);
    }

    @GetMapping("/api/v1/orders/{id}")
    public OrderResponse get(@PathVariable Long id) {
        return service.get(CurrentUser.get(), id);
    }

    @PostMapping("/api/v1/orders/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id) {
        return service.cancel(CurrentUser.get(), id);
    }

    // ----- restaurant owners -----

    @GetMapping("/api/v1/owner/orders")
    public PageResult<OrderResponse> forOwner(@RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return service.forRestaurantOwner(CurrentUser.get(), page, size);
    }

    /** CONFIRMED -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED */
    @PatchMapping("/api/v1/owner/orders/{id}/status")
    public OrderResponse advance(@PathVariable Long id, @RequestParam OrderStatus status) {
        return service.advance(CurrentUser.get(), id, status);
    }
}
