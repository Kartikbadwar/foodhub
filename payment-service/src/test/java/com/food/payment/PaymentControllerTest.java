package com.food.payment;

import com.food.common.web.CurrentUser;
import com.food.payment.controller.PaymentController;
import com.food.payment.dto.PaymentRequest;
import com.food.payment.dto.PaymentResponse;
import com.food.payment.service.PaymentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PaymentControllerTest {

    private final PaymentService service = mock(PaymentService.class);
    private final PaymentController controller = new PaymentController(service);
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
    void payPassesTheRequestAndTheCurrentUserToTheService() {
        PaymentRequest req = mock(PaymentRequest.class);
        PaymentResponse paid = mock(PaymentResponse.class);
        when(service.pay(user, req)).thenReturn(paid);

        assertSame(paid, controller.pay(req));
    }

    @Test
    void forOrderListsThePaymentsOfThatOrder() {
        PaymentResponse payment = mock(PaymentResponse.class);
        when(service.forOrder(user, 12L)).thenReturn(List.of(payment));

        assertEquals(List.of(payment), controller.forOrder(12L));
    }
}
