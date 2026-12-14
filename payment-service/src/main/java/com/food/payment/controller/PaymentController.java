package com.food.payment.controller;

import com.food.common.web.CurrentUser;
import com.food.payment.dto.PaymentRequest;
import com.food.payment.dto.PaymentResponse;
import com.food.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService service;

    /** Pay for an order. Send a new idempotencyKey per attempt; resending the SAME key never charges twice. */
    @PostMapping
    public PaymentResponse pay(@Valid @RequestBody PaymentRequest req) {
        return service.pay(CurrentUser.get(), req);
    }

    @GetMapping("/order/{orderId}")
    public List<PaymentResponse> forOrder(@PathVariable Long orderId) {
        return service.forOrder(CurrentUser.get(), orderId);
    }
}
