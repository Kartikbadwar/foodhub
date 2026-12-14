package com.food.order;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.exception.ServiceUnavailableException;
import com.food.order.client.CircuitBreakerRestaurantGateway;
import com.food.order.client.RestaurantClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CircuitBreakerRestaurantGatewayTest {

    private final RestaurantClient client = mock(RestaurantClient.class);
    private final QuoteRequest request = mock(QuoteRequest.class);
    private CircuitBreakerRestaurantGateway gateway;

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        CircuitBreakerFactory factory = mock(CircuitBreakerFactory.class);
        CircuitBreaker breaker = mock(CircuitBreaker.class);
        when(factory.create("restaurant")).thenReturn(breaker);
        // behave like a real breaker: run the call, and use the fallback when it throws
        when(breaker.run(any(Supplier.class), any(Function.class))).thenAnswer(inv -> {
            try {
                return ((Supplier<?>) inv.getArgument(0)).get();
            } catch (Throwable t) {
                return ((Function<Throwable, ?>) inv.getArgument(1)).apply(t);
            }
        });
        gateway = new CircuitBreakerRestaurantGateway(client, factory);
    }

    private static HttpClientErrorException clientError(HttpStatus status, String body) {
        return HttpClientErrorException.create(status, status.getReasonPhrase(), HttpHeaders.EMPTY,
                body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    @Test
    void successfulCallReturnsTheQuote() {
        QuoteResponse quote = mock(QuoteResponse.class);
        when(client.quote(1L, request)).thenReturn(quote);

        assertSame(quote, gateway.quote(1L, request));
    }

    @Test
    void restaurantSaying409BecomesAConflictWithItsMessage() {
        when(client.quote(1L, request)).thenThrow(clientError(HttpStatus.CONFLICT, "{\"detail\":\"Paneer is unavailable\"}"));

        ConflictException e = assertThrows(ConflictException.class, () -> gateway.quote(1L, request));

        assertEquals("Paneer is unavailable", e.getMessage());
    }

    @Test
    void restaurantSaying404BecomesNotFound() {
        when(client.quote(9L, request)).thenThrow(clientError(HttpStatus.NOT_FOUND, "{\"detail\":\"Restaurant not found\"}"));

        assertThrows(ResourceNotFoundException.class, () -> gateway.quote(9L, request));
    }

    @Test
    void otherClientErrorsBecomeBadRequestWithADefaultMessage() {
        when(client.quote(1L, request)).thenThrow(clientError(HttpStatus.UNPROCESSABLE_ENTITY, "not json"));

        BadRequestException e = assertThrows(BadRequestException.class, () -> gateway.quote(1L, request));

        assertEquals("The restaurant could not accept this order", e.getMessage());
    }

    @Test
    void connectionFailuresUseTheFallbackAndReportServiceUnavailable() {
        when(client.quote(1L, request)).thenThrow(new IllegalStateException("connection refused"));

        assertThrows(ServiceUnavailableException.class, () -> gateway.quote(1L, request));
    }
}
