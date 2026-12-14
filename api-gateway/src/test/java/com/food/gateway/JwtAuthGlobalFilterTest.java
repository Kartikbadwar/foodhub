package com.food.gateway;

import com.food.common.security.JwtTokens;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthGlobalFilterTest {

    private String secret;
    private JwtAuthGlobalFilter filter;
    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
    private final GatewayFilterChain chain = exchange -> {
        forwarded.set(exchange);
        return reactor.core.publisher.Mono.empty();
    };

    @BeforeEach
    void setUp() {
        secret = Encoders.BASE64.encode(Jwts.SIG.HS256.key().build().getEncoded());
        filter = new JwtAuthGlobalFilter(secret, "internal-secret");
        forwarded.set(null);
    }

    private MockServerWebExchange run(MockServerHttpRequest.BaseBuilder<?> request) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request.build());
        filter.filter(exchange, chain).block();
        return exchange;
    }

    private String token(long id, String role) {
        return new JwtTokens(secret).create(id, "u" + id + "@x.com", role, 60_000);
    }

    @Test
    void protectedRouteWithoutTokenIsRejected() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/orders"));
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void invalidTokenIsRejected() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/orders").header("Authorization", "Bearer not-a-jwt"));
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void validTokenIsForwardedWithIdentityHeaders() {
        run(MockServerHttpRequest.get("/api/v1/orders").header("Authorization", "Bearer " + token(42, "CUSTOMER")));
        assertNotNull(forwarded.get());
        var headers = forwarded.get().getRequest().getHeaders();
        assertEquals("42", headers.getFirst("X-User-Id"));
        assertEquals("u42@x.com", headers.getFirst("X-User-Email"));
        assertEquals("CUSTOMER", headers.getFirst("X-User-Role"));
        assertEquals("internal-secret", headers.getFirst("X-Internal-Token"));
    }

    @Test
    void identityHeadersSentByTheClientAreReplaced() {
        run(MockServerHttpRequest.get("/api/v1/orders")
                .header("Authorization", "Bearer " + token(5, "CUSTOMER"))
                .header("X-User-Id", "1")
                .header("X-User-Role", "ADMIN")
                .header("X-Internal-Token", "guess"));
        var headers = forwarded.get().getRequest().getHeaders();
        assertEquals("5", headers.getFirst("X-User-Id"));
        assertEquals("CUSTOMER", headers.getFirst("X-User-Role"));
        assertEquals("internal-secret", headers.getFirst("X-Internal-Token"));
    }

    @Test
    void spoofedIdentityHeadersAreRemovedOnPublicRoutes() {
        run(MockServerHttpRequest.get("/api/v1/restaurants/3/menu").header("X-User-Role", "ADMIN").header("X-User-Id", "1"));
        assertNotNull(forwarded.get());
        var headers = forwarded.get().getRequest().getHeaders();
        assertNull(headers.getFirst("X-User-Role"));
        assertNull(headers.getFirst("X-User-Id"));
        assertEquals("internal-secret", headers.getFirst("X-Internal-Token"));
    }

    @Test
    void authAndRestaurantBrowsingArePublic() {
        run(MockServerHttpRequest.post("/api/v1/auth/login"));
        assertNotNull(forwarded.get());
        forwarded.set(null);
        run(MockServerHttpRequest.get("/api/v1/restaurants"));
        assertNotNull(forwarded.get());
        forwarded.set(null);
        run(MockServerHttpRequest.get("/api/v1/restaurants/12"));
        assertNotNull(forwarded.get());
    }

    @Test
    void changingARestaurantOrOwnerRoutesNeedsLogin() {
        assertEquals(HttpStatus.UNAUTHORIZED,
                run(MockServerHttpRequest.post("/api/v1/restaurants")).getResponse().getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED,
                run(MockServerHttpRequest.get("/api/v1/owner/restaurants")).getResponse().getStatusCode());
        assertNull(forwarded.get());
    }
}
