package org.ost.marketplace.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks that the production profile has no default public base URL, so a start without APP_PUBLIC_URL fails. */
class ProductionPublicBaseUrlTest {

    private static StandardEnvironment productionEnvironment(Map<String, Object> variables) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addLast(new MapPropertySource("variables", variables));
        new YamlPropertySourceLoader().load("application-prod", new ClassPathResource("application-prod.yml"))
                .forEach(environment.getPropertySources()::addLast);
        return environment;
    }

    @Test
    void withoutAppPublicUrl_readingTheBaseUrlFails() {
        assertThatThrownBy(() -> productionEnvironment(Map.of()).getRequiredProperty("app.public-base-url"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("APP_PUBLIC_URL");
    }

    @Test
    void withAppPublicUrl_theBaseUrlIsThatValue() throws IOException {
        StandardEnvironment environment = productionEnvironment(Map.of("APP_PUBLIC_URL", "https://example.test"));

        assertThat(environment.getRequiredProperty("app.public-base-url")).isEqualTo("https://example.test");
    }
}
