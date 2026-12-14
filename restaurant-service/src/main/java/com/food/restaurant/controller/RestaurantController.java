package com.food.restaurant.controller;

import com.food.common.web.CurrentUser;
import com.food.common.web.PageResult;
import com.food.restaurant.dto.*;
import com.food.restaurant.service.RestaurantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class RestaurantController {

    private final RestaurantService service;

    // ----- public (the gateway lets these GETs through without a token) -----

    @GetMapping("/api/v1/restaurants")
    public PageResult<RestaurantResponse> search(@RequestParam(required = false) String q,
                                                 @RequestParam(required = false) String city,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "12") int size) {
        return service.search(q, city, page, size);
    }

    @GetMapping("/api/v1/restaurants/{id}")
    public RestaurantResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/api/v1/restaurants/{id}/menu")
    public List<MenuItemResponse> menu(@PathVariable Long id) {
        return service.menu(id);
    }

    // ----- restaurant owner / admin -----

    @GetMapping("/api/v1/owner/restaurants")
    public List<RestaurantResponse> mine() {
        return service.mine(CurrentUser.get());
    }

    @PostMapping("/api/v1/owner/restaurants")
    public ResponseEntity<RestaurantResponse> create(@Valid @RequestBody RestaurantRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(CurrentUser.get(), req));
    }

    @PutMapping("/api/v1/owner/restaurants/{id}")
    public RestaurantResponse update(@PathVariable Long id, @Valid @RequestBody RestaurantRequest req) {
        return service.update(CurrentUser.get(), id, req);
    }

    @PatchMapping("/api/v1/owner/restaurants/{id}/open")
    public RestaurantResponse setOpen(@PathVariable Long id, @RequestParam boolean value) {
        return service.setOpen(CurrentUser.get(), id, value);
    }

    @PostMapping("/api/v1/owner/restaurants/{id}/menu")
    public ResponseEntity<MenuItemResponse> addMenuItem(@PathVariable Long id, @Valid @RequestBody MenuItemRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addMenuItem(CurrentUser.get(), id, req));
    }

    @PutMapping("/api/v1/owner/menu/{itemId}")
    public MenuItemResponse updateMenuItem(@PathVariable Long itemId, @Valid @RequestBody MenuItemRequest req) {
        return service.updateMenuItem(CurrentUser.get(), itemId, req);
    }

    @PatchMapping("/api/v1/owner/menu/{itemId}/availability")
    public MenuItemResponse setAvailability(@PathVariable Long itemId, @RequestParam boolean value) {
        return service.setAvailability(CurrentUser.get(), itemId, value);
    }
}
