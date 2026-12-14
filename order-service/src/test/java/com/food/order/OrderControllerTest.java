package com.food.order;

import com.food.common.web.CurrentUser;
import com.food.common.web.PageResult;
import com.food.order.controller.OrderController;
import com.food.order.dto.CreateOrderRequest;
import com.food.order.dto.OrderResponse;
import com.food.order.entity.OrderStatus;
import com.food.order.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderControllerTest {

    private final OrderService service = mock(OrderService.class);
    private final OrderController controller = new OrderController(service);
    private final CurrentUser user = new CurrentUser(5L, "asha@example.com", "CUSTOMER");

    @BeforeEach
    void signIn() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(CurrentUser.class.getName(), user);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void signOut() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @SuppressWarnings("unchecked")
    void createReturns201WithTheNewOrder() {
        CreateOrderRequest req = mock(CreateOrderRequest.class);
        OrderResponse created = mock(OrderResponse.class);
        when(service.create(user, req)).thenReturn(created);

        ResponseEntity<OrderResponse> res = controller.create(req);

        assertEquals(201, res.getStatusCode().value());
        assertSame(created, res.getBody());
    }

    @Test
    @SuppressWarnings("unchecked")
    void mineAndOwnerListsPassThePagingAndTheCurrentUser() {
        PageResult<OrderResponse> page = mock(PageResult.class);
        when(service.mine(user, 1, 5)).thenReturn(page);
        when(service.forRestaurantOwner(user, 0, 20)).thenReturn(page);

        assertSame(page, controller.mine(1, 5));
        assertSame(page, controller.forOwner(0, 20));
    }

    @Test
    void getCancelAndAdvanceUseTheCurrentUser() {
        OrderResponse order = mock(OrderResponse.class);
        when(service.get(user, 9L)).thenReturn(order);
        when(service.cancel(user, 9L)).thenReturn(order);
        when(service.advance(user, 9L, OrderStatus.PREPARING)).thenReturn(order);

        assertSame(order, controller.get(9L));
        assertSame(order, controller.cancel(9L));
        assertSame(order, controller.advance(9L, OrderStatus.PREPARING));
        verify(service).cancel(user, 9L);
    }
}
