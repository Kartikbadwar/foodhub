package com.food.notification.repository;

import com.food.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    boolean existsByEventId(String eventId);

    List<Notification> findTop50ByUserIdOrderByIdDesc(Long userId);
}
