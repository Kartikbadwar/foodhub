package com.food.notification.controller;

import com.food.common.web.CurrentUser;
import com.food.notification.dto.NotificationResponse;
import com.food.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository repository;

    /** My latest 50 notifications. */
    @GetMapping
    public List<NotificationResponse> mine() {
        return repository.findTop50ByUserIdOrderByIdDesc(CurrentUser.get().id()).stream().map(NotificationResponse::from).toList();
    }
}
