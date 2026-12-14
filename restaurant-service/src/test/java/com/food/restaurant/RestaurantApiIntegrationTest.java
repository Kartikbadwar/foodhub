package com.food.restaurant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the real restaurant service on a random port against in-memory H2 and calls it the way the gateway does:
 * with the shared internal token and the X-User-* identity headers.
 */
@SpringBootTest(classes = RestaurantServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@ActiveProfiles("test")
class RestaurantApiIntegrationTest {

    @Value("${local.server.port}") int port;
    @Value("${app.internal-token}") String internalToken;

    private final HttpClient http = HttpClient.newHttpClient();

    private static final String RESTAURANT = "{\"name\":\"Integration Cafe\",\"description\":\"test\","
            + "\"city\":\"Pune\",\"address\":\"1 Test Road\"}";
    private static final String DISH = "{\"name\":\"Test Dish\",\"description\":\"tasty\",\"price\":199.00,\"veg\":true}";

    /** userId/role null = anonymous call (only the internal token). */
    private HttpResponse<String> call(String method, String path, Long userId, String role, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Internal-Token", internalToken);
        if (userId != null) {
            b.header("X-User-Id", String.valueOf(userId))
                    .header("X-User-Email", "user" + userId + "@test.com")
                    .header("X-User-Role", role);
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String find(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertTrue(m.find(), "Pattern " + regex + " not found in: " + json);
        return m.group(1);
    }

    private static boolean ok(HttpResponse<String> r) {
        return r.statusCode() >= 200 && r.statusCode() < 300;
    }

    private String createRestaurant(long ownerId) throws Exception {
        HttpResponse<String> r = call("POST", "/api/v1/owner/restaurants", ownerId, "RESTAURANT_OWNER", RESTAURANT);
        assertEquals(201, r.statusCode(), "create restaurant failed: " + r.body());
        return find(r.body(), "\"id\"\\s*:\\s*(\\d+)");
    }

    @Test
    void callsWithoutTheInternalTokenAreRejected() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/restaurants")).GET().build();
        assertEquals(401, http.send(req, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void seededRestaurantsAndMenusAreListedPublicly() throws Exception {
        HttpResponse<String> list = call("GET", "/api/v1/restaurants", null, null, null);
        assertTrue(ok(list), "list failed: " + list.body());
        assertTrue(list.body().contains("Spice Garden"), "demo restaurants should be seeded");

        String id = find(list.body(), "\"id\"\\s*:\\s*(\\d+)");
        HttpResponse<String> menu = call("GET", "/api/v1/restaurants/" + id + "/menu", null, null, null);
        assertTrue(ok(menu), "menu failed: " + menu.body());
        assertTrue(menu.body().contains("\"price\""), "menu items should have prices");
    }

    @Test
    void ownerCanCreateRestaurantAndAddMenuItem() throws Exception {
        String id = createRestaurant(9001);
        HttpResponse<String> dish = call("POST", "/api/v1/owner/restaurants/" + id + "/menu", 9001L, "RESTAURANT_OWNER", DISH);
        assertEquals(201, dish.statusCode(), "add dish failed: " + dish.body());

        HttpResponse<String> menu = call("GET", "/api/v1/restaurants/" + id + "/menu", null, null, null);
        assertTrue(menu.body().contains("Test Dish"), "the new dish should be on the public menu");
    }

    @Test
    void customersCannotUseOwnerEndpoints() throws Exception {
        int status = call("POST", "/api/v1/owner/restaurants", 9002L, "CUSTOMER", RESTAURANT).statusCode();
        assertEquals(403, status);
    }

    @Test
    void ownerCannotEditAnotherOwnersRestaurant() throws Exception {
        String id = createRestaurant(9003);
        int status = call("PUT", "/api/v1/owner/restaurants/" + id, 9004L, "RESTAURANT_OWNER", RESTAURANT).statusCode();
        assertTrue(status == 403 || status == 404, "expected 403/404 but was " + status);
    }

    // ---------------------------------------------------------------- menu editing and quotes

    private String addDish(String restaurantId, long ownerId) throws Exception {
        HttpResponse<String> r = call("POST", "/api/v1/owner/restaurants/" + restaurantId + "/menu", ownerId, "RESTAURANT_OWNER", DISH);
        assertEquals(201, r.statusCode(), "add dish failed: " + r.body());
        return find(r.body(), "\"id\"\\s*:\\s*(\\d+)");
    }

    private static String quoteBody(String itemId, int quantity) {
        return "{\"items\":[{\"menuItemId\":" + itemId + ",\"quantity\":" + quantity + "}]}";
    }

    @Test
    void ownerCanUpdateAMenuItemsPrice() throws Exception {
        String restaurantId = createRestaurant(9101);
        String itemId = addDish(restaurantId, 9101);

        HttpResponse<String> updated = call("PUT", "/api/v1/owner/menu/" + itemId, 9101L, "RESTAURANT_OWNER",
                "{\"name\":\"Test Dish\",\"description\":\"tasty\",\"price\":249.00,\"veg\":true}");
        assertTrue(ok(updated), "update failed: " + updated.body());

        assertTrue(call("GET", "/api/v1/restaurants/" + restaurantId + "/menu", null, null, null).body().contains("249"));
    }

    @Test
    void quoteReturnsTheCurrentPrices() throws Exception {
        String restaurantId = createRestaurant(9102);
        String itemId = addDish(restaurantId, 9102);

        HttpResponse<String> quote = call("POST", "/internal/restaurants/" + restaurantId + "/quote", null, null, quoteBody(itemId, 2));

        assertTrue(ok(quote), "quote failed: " + quote.body());
        assertTrue(quote.body().contains("199"), "the quote should use the menu price");
    }

    @Test
    void anUnavailableItemCannotBeQuoted() throws Exception {
        String restaurantId = createRestaurant(9103);
        String itemId = addDish(restaurantId, 9103);

        assertTrue(ok(call("PATCH", "/api/v1/owner/menu/" + itemId + "/availability?value=false", 9103L, "RESTAURANT_OWNER", null)));

        assertEquals(409, call("POST", "/internal/restaurants/" + restaurantId + "/quote", null, null, quoteBody(itemId, 1)).statusCode());
    }

    @Test
    void aClosedRestaurantRejectsQuotesUntilItReopens() throws Exception {
        String restaurantId = createRestaurant(9104);
        String itemId = addDish(restaurantId, 9104);

        assertTrue(ok(call("PATCH", "/api/v1/owner/restaurants/" + restaurantId + "/open?value=false", 9104L, "RESTAURANT_OWNER", null)));
        assertEquals(409, call("POST", "/internal/restaurants/" + restaurantId + "/quote", null, null, quoteBody(itemId, 1)).statusCode());

        assertTrue(ok(call("PATCH", "/api/v1/owner/restaurants/" + restaurantId + "/open?value=true", 9104L, "RESTAURANT_OWNER", null)));
        assertTrue(ok(call("POST", "/internal/restaurants/" + restaurantId + "/quote", null, null, quoteBody(itemId, 1))));
    }

    @Test
    void quotingAnUnknownItemIsRejected() throws Exception {
        String restaurantId = createRestaurant(9105);

        int status = call("POST", "/internal/restaurants/" + restaurantId + "/quote", null, null, quoteBody("999999", 1)).statusCode();

        assertTrue(status >= 400 && status < 500, "expected a client error but was " + status);
    }
}
