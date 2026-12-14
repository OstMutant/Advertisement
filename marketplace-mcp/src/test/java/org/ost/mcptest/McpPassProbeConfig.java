package org.ost.mcptest;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.ost.mcp.config.McpAuthProperties;
import org.ost.mcp.config.McpProperties;
import org.ost.mcp.config.McpPublicOperations;
import org.ost.mcp.config.McpSecurityConfig;
import org.ost.mcp.tools.PublicOperation;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** Test wiring for the chain with an issuer set, its keys served by {@link TestPassIssuer}; it lives outside {@code org.ost.mcp} so the module's component scan never picks it up. */
@Configuration
@EnableWebSecurity
@EnableWebMvc
@Import({McpSecurityConfig.class, McpPublicOperations.class})
public class McpPassProbeConfig {

    @Bean
    McpProperties mcpProperties() {
        return new McpProperties("http://localhost:8080", List.of("http://localhost:*"));
    }

    @Bean
    McpAuthProperties mcpAuthProperties() {
        return new McpAuthProperties(TestPassIssuer.ISSUER, TestPassIssuer.shared().internalBaseUrl());
    }

    @Bean
    SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }

    @Bean
    ProbeTools probeTools() {
        return new ProbeTools();
    }

    /** One public operation and one secured one, so the chain has a public set to decide on. */
    public static class ProbeTools {

        @PublicOperation
        @McpTool(name = "listTaxons", description = "Probe public operation")
        public String listTaxons() {
            return "read";
        }

        @McpTool(name = "createAdvertisement", description = "Probe write")
        public String createAdvertisement() {
            return "write";
        }
    }

    /** Answers {@code /mcp} and remembers how often a POST reached it and with which body, so the test sees what the chain let through. */
    @RestController
    public static class ProbeController {

        private final AtomicInteger posts = new AtomicInteger();
        private final AtomicReference<String> lastBody = new AtomicReference<>();

        @PostMapping("/mcp")
        String ok(@RequestBody(required = false) String body) {
            posts.incrementAndGet();
            lastBody.set(body);
            return "ok";
        }

        @GetMapping("/mcp")
        String okGet() {
            return "ok";
        }

        @DeleteMapping("/mcp")
        String okDelete() {
            return "ok";
        }

        public int posts() {
            return posts.get();
        }

        public String lastBody() {
            return lastBody.get();
        }
    }
}
