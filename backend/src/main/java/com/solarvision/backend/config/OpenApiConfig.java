package com.solarvision.backend.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI (Swagger) description of the REST API, generated from the controllers.
 * Protected endpoints use a JWT: sign in with POST /api/auth/login, then click "Authorize".
 * Swagger UI is switched off in production (see application-prod.properties).
 */
@Configuration
@OpenAPIDefinition(
    info = @Info(
        title = "SolarVision AI API",
        version = "1.0",
        description = "Solar monitoring, alerts, inspections, reports and user management for one solar company."),
    security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(
    name = "bearerAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT")
public class OpenApiConfig {
}
