package org.ost.restapi.config;

import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import org.springframework.context.annotation.Configuration;

/** Declares the bearer (API key or pass) and HTTP Basic schemes that {@link ApiSecurityConfig} enforces, for Swagger UI's Authorize flow. */
@Configuration
@SecurityScheme(name = "bearerKey", type = SecuritySchemeType.HTTP, scheme = "bearer", in = SecuritySchemeIn.HEADER,
        description = "API key issued via POST /api/api-keys, or a signed access pass (JWT), sent as 'Authorization: Bearer <key or pass>'. A pass holds no administrator or moderator right, deletes no account and does not manage API keys.")
@SecurityScheme(name = "basicAuth", type = SecuritySchemeType.HTTP, scheme = "basic", in = SecuritySchemeIn.HEADER,
        description = "Account email/password — used only to issue a new API key via POST /api/api-keys.")
public class OpenApiConfig {
}
