package com.food.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Services only accept calls that carry the shared internal token (added by the gateway, or by another
 * service). So even if someone reaches a service port directly, they cannot pretend to be a user.
 * The gateway forwards the verified identity as X-User-Id / X-User-Email / X-User-Role.
 */
@Component
public class InternalAuthFilter extends OncePerRequestFilter {

    private final byte[] token;

    public InternalAuthFilter(@Value("${app.internal-token}") String token) {
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String supplied = req.getHeader("X-Internal-Token");
        if (supplied == null || !MessageDigest.isEqual(token, supplied.getBytes(StandardCharsets.UTF_8))) {
            reject(res);
            return;
        }
        String userId = req.getHeader("X-User-Id");
        if (userId != null) {
            try {
                req.setAttribute(CurrentUser.ATTRIBUTE,
                        new CurrentUser(Long.valueOf(userId), req.getHeader("X-User-Email"), req.getHeader("X-User-Role")));
            } catch (NumberFormatException e) {
                reject(res);
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private void reject(HttpServletResponse res) throws IOException {
        res.setStatus(401);
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.getWriter().write("{\"status\":401,\"title\":\"Unauthorized\",\"detail\":\"Call this service through the API gateway\"}");
    }
}
