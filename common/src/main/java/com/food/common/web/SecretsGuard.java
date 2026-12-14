package com.food.common.web;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Map;

/** In the "prod" profile the app refuses to start if a secret still has its development default. */
@Component
public class SecretsGuard implements InitializingBean {

    /** The default values used in each service's application.yml for local development. */
    static final Map<String, String> DEV_DEFAULTS = Map.of(
            "app.internal-token", "dev-internal-token-change-me",
            "app.jwt.secret", "ZGV2LW9ubHktc2VjcmV0LWtleS1jaGFuZ2UtbWUtaW4tcHJvZHVjdGlvbi0xMjM0NTY3OA==",
            "app.admin.password", "Admin@12345");

    private final Environment env;

    public SecretsGuard(Environment env) {
        this.env = env;
    }

    @Override
    public void afterPropertiesSet() {
        if (!env.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        DEV_DEFAULTS.forEach((property, devDefault) -> {
            if (devDefault.equals(env.getProperty(property))) {
                throw new IllegalStateException("Property '" + property + "' still has its development default. "
                        + "Set a real secret through the environment (see .env.example).");
            }
        });
    }
}
