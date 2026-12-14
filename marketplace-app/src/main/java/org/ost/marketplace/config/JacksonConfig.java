package org.ost.marketplace.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Defines the userSettingsObjectMapper bean. */
@Configuration
public class JacksonConfig {

    // Overrides UserAutoConfiguration's own conditional bean of the same name -- unconditional, so this one wins.
    @Bean("userSettingsObjectMapper")
    public tools.jackson.databind.ObjectMapper objectMapper() {
        return JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }
}
