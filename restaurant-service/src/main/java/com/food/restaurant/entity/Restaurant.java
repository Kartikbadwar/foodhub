package com.food.restaurant.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "restaurants")
@Getter @Setter @NoArgsConstructor
public class Restaurant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The user (in auth-service) who owns this restaurant. Only an id: services do not share tables. */
    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, length = 300)
    private String address;

    @Column(length = 500)
    private String imageUrl;

    /** A closed restaurant cannot receive orders. */
    @Column(name = "is_open", nullable = false)
    private boolean open = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
