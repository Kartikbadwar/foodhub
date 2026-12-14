package com.food.gateway;

import com.food.common.security.JwtTokens;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * The only place where JWTs are checked. For protected routes it verifies the token and forwards the identity
 * as X-User-* headers plus the shared X-Internal-Token. Downstream services trust those headers (and only those).
 */
@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    /** Browsing restaurants and menus is public: GET /restaurants, /restaurants/{id}, /restaurants/{id}/menu. */
    private static final Pattern PUBLIC_GET = Pattern.compile("^/api/v1/restaurants(/\\d+(/menu)?)?$");

    private final JwtTokens tokens;
    private final String internalToken;

    public JwtAuthGlobalFilter(@Value("${app.jwt.secret}") String jwtSecret,
                               @Value("${app.internal-token}") String internalToken) {
        this.tokens = new JwtTokens(jwtSecret);
        this.internalToken = internalToken;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        ServerHttpRequest.Builder builder = request.mutate().headers(h -> {
            // never trust identity headers that came from a client
            h.remove("X-User-Id");
            h.remove("X-User-Email");
            h.remove("X-User-Role");
            h.set("X-Internal-Token", internalToken);
        });

        if (!isPublic(request)) {
            String auth = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (auth == null || !auth.startsWith("Bearer ")) {
                return unauthorized(exchange, "Missing bearer token");
            }
            try {
                Claims claims = tokens.parse(auth.substring(7));
                builder.headers(h -> {
                    h.set("X-User-Id", claims.getSubject());
                    h.set("X-User-Email", String.valueOf(claims.get("email", String.class)));
                    h.set("X-User-Role", String.valueOf(claims.get("role", String.class)));
                });
            } catch (JwtException | IllegalArgumentException e) {
                return unauthorized(exchange, "Invalid or expired token");
            }
        }
        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    private boolean isPublic(ServerHttpRequest request) {
        String path = request.getPath().value();
        if (request.getMethod() == HttpMethod.OPTIONS) return true;
        if (path.startsWith("/api/v1/auth/")) return true;
        return request.getMethod() == HttpMethod.GET && PUBLIC_GET.matcher(path).matches();
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String detail) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        byte[] body = ("{\"status\":401,\"title\":\"Unauthorized\",\"detail\":\"" + detail + "\"}").getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
