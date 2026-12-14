package com.food.restaurant.dto;

import com.food.restaurant.entity.Restaurant;

public record RestaurantResponse(Long id, Long ownerId, String name, String description, String city, String address, boolean open, String imageUrl) {
    public static RestaurantResponse from(Restaurant r) {
        return new RestaurantResponse(r.getId(), r.getOwnerId(), r.getName(), r.getDescription(), r.getCity(), r.getAddress(), r.isOpen(), r.getImageUrl());
    }
}
