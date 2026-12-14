package com.food.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the real auth service (Spring context, Flyway migrations, JPA, JWT) on a random port against in-memory H2
 * and talks to it over HTTP, the same way the API gateway would.
 */
@SpringBootTest(classes = AuthServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@ActiveProfiles("test")
class AuthApiIntegrationTest {

    @Value("${local.server.port}") int port;
    @Value("${app.internal-token}") String internalToken;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Internal-Token", internalToken)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String find(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertTrue(m.find(), "Pattern " + regex + " not found in: " + json);
        return m.group(1);
    }

    private static boolean ok(HttpResponse<String> r) {
        return r.statusCode() >= 200 && r.statusCode() < 300;
    }

    private static String registerBody(String email, String role) {
        return "{\"name\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"Password@123\""
                + (role == null ? "" : ",\"role\":\"" + role + "\"") + "}";
    }

    @Test
    void registerThenLoginIssuesTokens() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@test.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", registerBody(email, null));
        assertTrue(ok(reg), "register failed: " + reg.body());
        find(reg.body(), "\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

        HttpResponse<String> login = post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"Password@123\"}");
        assertTrue(ok(login), "login failed: " + login.body());
        find(login.body(), "\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
        find(login.body(), "\"refreshToken\"\\s*:\\s*\"([^\"]+)\"");
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        String email = "dup-" + UUID.randomUUID() + "@test.com";
        assertTrue(ok(post("/api/v1/auth/register", registerBody(email, null))));
        assertEquals(409, post("/api/v1/auth/register", registerBody(email, null)).statusCode());
    }

    @Test
    void adminAccountsCannotBeSelfRegistered() throws Exception {
        int status = post("/api/v1/auth/register", registerBody("admin-" + UUID.randomUUID() + "@test.com", "ADMIN")).statusCode();
        assertTrue(status >= 400 && status < 500, "expected a client error but was " + status);
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        String email = "pw-" + UUID.randomUUID() + "@test.com";
        assertTrue(ok(post("/api/v1/auth/register", registerBody(email, null))));
        int status = post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"not-the-password\"}").statusCode();
        assertTrue(status == 400 || status == 401 || status == 403, "expected a rejection but was " + status);
    }

    @Test
    void refreshTokenRotatesAndOldOneStopsWorking() throws Exception {
        String email = "refresh-" + UUID.randomUUID() + "@test.com";
        String oldRefresh = find(post("/api/v1/auth/register", registerBody(email, null)).body(),
                "\"refreshToken\"\\s*:\\s*\"([^\"]+)\"");

        HttpResponse<String> renewed = post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + oldRefresh + "\"}");
        assertTrue(ok(renewed), "refresh failed: " + renewed.body());
        assertNotEquals(oldRefresh, find(renewed.body(), "\"refreshToken\"\\s*:\\s*\"([^\"]+)\""));

        int reuse = post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + oldRefresh + "\"}").statusCode();
        assertTrue(reuse >= 400 && reuse < 500, "the used refresh token must be rejected, was " + reuse);
    }
}
