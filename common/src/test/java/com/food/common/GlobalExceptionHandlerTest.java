package com.food.common;

import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.ForbiddenException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.exception.ServiceUnavailableException;
import com.food.common.exception.UnauthorizedException;
import com.food.common.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void eachCustomExceptionMapsToItsHttpStatus() {
        assertEquals(404, handler.notFound(new ResourceNotFoundException("missing")).getStatus());
        assertEquals(400, handler.badRequest(new BadRequestException("bad")).getStatus());
        assertEquals(409, handler.conflict(new ConflictException("clash")).getStatus());
        assertEquals(401, handler.unauthorized(new UnauthorizedException("login")).getStatus());
        assertEquals(403, handler.forbidden(new ForbiddenException("no")).getStatus());
        assertEquals(503, handler.unavailable(new ServiceUnavailableException("down")).getStatus());
    }

    @Test
    void errorBodyCarriesTheMessageAndATimestamp() {
        ProblemDetail p = handler.notFound(new ResourceNotFoundException("Order 5 not found"));

        assertEquals("Order 5 not found", p.getDetail());
        assertNotNull(p.getProperties().get("timestamp"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void validationErrorsListEveryBadField() {
        MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
        BindingResult binding = mock(BindingResult.class);
        when(ex.getBindingResult()).thenReturn(binding);
        when(binding.getFieldErrors()).thenReturn(List.of(
                new FieldError("req", "email", "must be a valid email"),
                new FieldError("req", "password", "too short")));

        ProblemDetail p = handler.validation(ex);

        assertEquals(400, p.getStatus());
        Map<String, String> errors = (Map<String, String>) p.getProperties().get("errors");
        assertEquals("must be a valid email", errors.get("email"));
        assertEquals("too short", errors.get("password"));
    }

    @Test
    void malformedRequestsAreBadRequests() {
        assertEquals(400, handler.unreadable(new IllegalArgumentException("bad json")).getStatus());
    }

    @Test
    void databaseConstraintViolationsBecomeConflicts() {
        ProblemDetail p = handler.integrity(new DataIntegrityViolationException("duplicate key"));

        assertEquals(409, p.getStatus());
        assertEquals("Request conflicts with existing data", p.getDetail());
    }

    @Test
    void unexpectedErrorsHideTheirDetails() {
        ProblemDetail p = handler.unexpected(new RuntimeException("secret stack detail"));

        assertEquals(500, p.getStatus());
        assertEquals("Something went wrong", p.getDetail());
    }
}
