package com.food.restaurant.repository;

import com.food.restaurant.entity.Restaurant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    @Query("""
            select r from Restaurant r
            where (:q = '' or lower(r.name) like lower(concat('%', :q, '%')))
              and (:city = '' or lower(r.city) = lower(:city))
            """)
    Page<Restaurant> search(@Param("q") String q, @Param("city") String city, Pageable pageable);

    List<Restaurant> findByOwnerIdOrderByIdDesc(Long ownerId);
}
