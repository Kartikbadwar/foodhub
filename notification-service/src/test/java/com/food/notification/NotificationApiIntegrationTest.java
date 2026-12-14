package com.food.notification;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real service on a random port with in-memory H2, called the way the gateway calls it. */
@SpringBootTest(classes = NotificationServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@ActiveProfiles("test")
class NotificationApiIntegrationTest {

    @Value("${local.server.port}") int port;
    @Value("${app.internal-token}") String internalToken;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path, boolean withToken, Long userId) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (withToken) b.header("X-Internal-Token", internalToken);
        if (userId != null) {
            b.header("X-User-Id", String.valueOf(userId)).header("X-User-Email", "user" + userId + "@test.com").header("X-User-Role", "CUSTOMER");
        }
        return http.send(b.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void callsWithoutTheInternalTokenAreRejected() throws Exception {
        assertEquals(401, get("/api/v1/notifications", false, null).statusCode());
    }

    @Test
    void aNewUserHasNoNotifications() throws Exception {
        HttpResponse<String> r = get("/api/v1/notifications", true, 777001L);
        assertEquals(200, r.statusCode());
        assertEquals("[]", r.body().trim());
    }
}
