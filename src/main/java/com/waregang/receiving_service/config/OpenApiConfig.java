package com.waregang.receiving_service.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        final String securitySchemeName = "sessionAuth";
        return new OpenAPI()
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName))
                .components(new Components()
                        .addSecuritySchemes(securitySchemeName,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("APP_SESSION")
                                        .description("Session-based authentication using APP_SESSION cookie")));
    }

    @Bean
    public OperationCustomizer idempotencyHeaderCustomizer() {
        return (operation, _) -> {
            operation.addParametersItem(new Parameter()
                    .in("header")
                    .name("X-Idempotency-Key")
                    .description("Уникальный ключ идемпотентности запроса")
                    .required(false)
                    .schema(new StringSchema()));
            return operation;
        };
    }
}