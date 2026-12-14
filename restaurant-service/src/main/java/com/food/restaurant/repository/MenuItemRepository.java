package com.food.restaurant.repository;

import com.food.restaurant.entity.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    List<MenuItem> findByRestaurantIdOrderByIdAsc(Long restaurantId);

    List<MenuItem> findByRestaurantIdAndIdIn(Long restaurantId, Collection<Long> ids);
}
