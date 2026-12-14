package com.food.common;

import com.food.common.web.SecretsGuard;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class SecretsGuardTest {

    @Test
    void prodRefusesDevelopmentDefaults() {
        MockEnvironment env = new MockEnvironment().withProperty("app.internal-token", "dev-internal-token-change-me");
        env.setActiveProfiles("prod");
        assertThrows(IllegalStateException.class, () -> new SecretsGuard(env).afterPropertiesSet());
    }

    @Test
    void prodAcceptsRealSecrets() {
        MockEnvironment env = new MockEnvironment().withProperty("app.internal-token", "a-long-random-value");
        env.setActiveProfiles("prod");
        assertDoesNotThrow(() -> new SecretsGuard(env).afterPropertiesSet());
    }

    @Test
    void devAllowsDefaults() {
        MockEnvironment env = new MockEnvironment().withProperty("app.internal-token", "dev-internal-token-change-me");
        assertDoesNotThrow(() -> new SecretsGuard(env).afterPropertiesSet());
    }
}
