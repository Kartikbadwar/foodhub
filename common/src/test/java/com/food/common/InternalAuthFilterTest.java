package com.food.common;

import com.food.common.exception.ForbiddenException;
import com.food.common.exception.UnauthorizedException;
import com.food.common.web.CurrentUser;
import com.food.common.web.InternalAuthFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.*;

class InternalAuthFilterTest {

    private final InternalAuthFilter filter = new InternalAuthFilter("secret-token");

    @AfterEach
    void cleanUp() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void requestWithoutInternalTokenIsRejected() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/orders"), res, chain);
        assertEquals(401, res.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void requestWithWrongTokenIsRejected() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/orders");
        req.addHeader("X-Internal-Token", "wrong");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        assertEquals(401, res.getStatus());
    }

    @Test
    void validTokenPassesAndExposesTheUser() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/orders");
        req.addHeader("X-Internal-Token", "secret-token");
        req.addHeader("X-User-Id", "42");
        req.addHeader("X-User-Email", "a@b.com");
        req.addHeader("X-User-Role", "CUSTOMER");
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertNotNull(chain.getRequest());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        CurrentUser user = CurrentUser.get();
        assertEquals(42L, user.id());
        assertEquals("a@b.com", user.email());
        assertEquals("CUSTOMER", user.role());
    }

    @Test
    void currentUserIsMissingWhenNoIdentityHeadersAreSent() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/internal/restaurants/1/quote");
        req.addHeader("X-Internal-Token", "secret-token");
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertNotNull(chain.getRequest());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        assertThrows(UnauthorizedException.class, CurrentUser::get);
    }

    @Test
    void malformedUserIdIsRejected() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/orders");
        req.addHeader("X-Internal-Token", "secret-token");
        req.addHeader("X-User-Id", "not-a-number");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        assertEquals(401, res.getStatus());
    }

    @Test
    void actuatorIsNotProtected() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), res, chain);
        assertEquals(200, res.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void roleChecks() {
        CurrentUser owner = new CurrentUser(1L, "o@x.com", "RESTAURANT_OWNER");
        assertSame(owner, owner.requireRole("RESTAURANT_OWNER", "ADMIN"));
        assertThrows(ForbiddenException.class, () -> owner.requireRole("ADMIN"));
        assertTrue(new CurrentUser(2L, "a@x.com", "ADMIN").isAdmin());
    }
}
