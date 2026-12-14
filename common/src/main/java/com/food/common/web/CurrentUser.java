package com.food.common.web;

import com.food.common.exception.ForbiddenException;
import com.food.common.exception.UnauthorizedException;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Arrays;

/**
 * The logged-in user, as told by the API gateway (it validates the JWT and forwards X-User-* headers).
 * Downstream services never see the token itself.
 */
public record CurrentUser(Long id, String email, String role) {

    static final String ATTRIBUTE = CurrentUser.class.getName();

    public static CurrentUser get() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        Object user = attrs == null ? null : attrs.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (user instanceof CurrentUser current) {
            return current;
        }
        throw new UnauthorizedException("Authentication required");
    }

    public boolean isAdmin() {
        return Roles.ADMIN.equals(role);
    }

    /** Throws 403 unless the user has one of the given roles. Returns this for chaining. */
    public CurrentUser requireRole(String... allowed) {
        if (Arrays.stream(allowed).noneMatch(r -> r.equals(role))) {
            throw new ForbiddenException("You do not have permission for this action");
        }
        return this;
    }
}
