package com.food.notification;

import com.food.common.web.CurrentUser;
import com.food.notification.controller.NotificationController;
import com.food.notification.dto.NotificationResponse;
import com.food.notification.entity.Notification;
import com.food.notification.repository.NotificationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NotificationControllerTest {

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationController controller = new NotificationController(repository);

    @BeforeEach
    void signIn() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(CurrentUser.class.getName(), new CurrentUser(5L, "asha@example.com", "CUSTOMER"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void signOut() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void mineReturnsTheLatestNotificationsOfTheCurrentUser() {
        Notification n = new Notification();
        n.setSubject("Order placed");
        n.setMessage("Your order #1 was placed");
        when(repository.findTop50ByUserIdOrderByIdDesc(5L)).thenReturn(List.of(n));

        List<NotificationResponse> result = controller.mine();

        assertEquals(1, result.size());
        assertEquals("Order placed", result.get(0).subject());
        assertEquals("Your order #1 was placed", result.get(0).message());
    }
}
