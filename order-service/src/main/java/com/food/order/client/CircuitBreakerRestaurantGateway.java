package com.food.order.client;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Calls restaurant-service through a Resilience4j circuit breaker (timeout 4s, opens after half of the recent
 * calls fail, then fails fast for 15s). Business answers such as "item unavailable" (HTTP 4xx) are NOT failures
 * and never open the circuit; only timeouts, connection errors and 5xx do.
 */
@Component
public class CircuitBreakerRestaurantGateway implements RestaurantGateway {

    private static final Logger log = LoggerFactory.getLogger(CircuitBreakerRestaurantGateway.class);
    private static final Pattern DETAIL = Pattern.compile("\"detail\"\\s*:\\s*\"([^\"]*)\"");

    private record Result(QuoteResponse quote, int status, String detail) {}

    private final RestaurantClient client;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public CircuitBreakerRestaurantGateway(RestaurantClient client, CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.client = client;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    @Override
    public QuoteResponse quote(Long restaurantId, QuoteRequest request) {
        Result result = circuitBreakerFactory.create("restaurant").run(() -> {
            try {
                return new Result(client.quote(restaurantId, request), 200, null);
            } catch (HttpClientErrorException e) {
                return new Result(null, e.getStatusCode().value(), detailOf(e.getResponseBodyAsString()));
            }
        }, throwable -> {
            log.warn("restaurant-service call failed or circuit open: {}", throwable.toString());
            throw new ServiceUnavailableException("Restaurants are temporarily unavailable, please try again in a moment");
        });

        return switch (result.status()) {
            case 200 -> result.quote();
            case 404 -> throw new ResourceNotFoundException(result.detail());
            case 409 -> throw new ConflictException(result.detail());
            default -> throw new BadRequestException(result.detail());
        };
    }

    private static String detailOf(String body) {
        Matcher m = DETAIL.matcher(body == null ? "" : body);
        return m.find() ? m.group(1) : "The restaurant could not accept this order";
    }
}
