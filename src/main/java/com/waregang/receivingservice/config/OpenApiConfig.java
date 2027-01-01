package com.waregang.receivingservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import java.util.Set;

@Configuration
public class OpenApiConfig {

    private static final String SESSION_SCHEME = "sessionAuth";
    private static final String CSRF_SCHEME = "csrfToken";
    private static final Set<String> IDEMPOTENCY_EXCLUDED_PATHS = Set.of(
            "/api/auth/login",
            "/api/auth/logout",
            "/api/receiving-service/ai-chat/{version}/questions",
            "/api/receiving-service/ai-chat/{version}/documents"
    );

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .addSecurityItem(new SecurityRequirement().addList(SESSION_SCHEME).addList(CSRF_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(SESSION_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("APP_SESSION")
                                        .description("Session-based authentication using APP_SESSION cookie"))
                        .addSecuritySchemes(CSRF_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .name("X-XSRF-TOKEN")
                                        .description("CSRF token copied from XSRF-TOKEN cookie (required on mutating requests except /api/auth/login)")));
    }

    @Bean
    public OperationCustomizer idempotencyHeaderCustomizer() {
        return (operation, handlerMethod) -> {
            if (isLoginEndpoint(handlerMethod.getBeanType(), handlerMethod.getMethod())) {
                operation.setSecurity(java.util.List.of());
            }
            if (isPostEndpoint(handlerMethod.getMethod())
                    && !isExcludedFromIdempotency(handlerMethod.getBeanType(), handlerMethod.getMethod())) {
                operation.addParametersItem(new Parameter()
                        .in("header")
                        .name("X-Idempotency-Key")
                        .description("Уникальный ключ идемпотентности POST-запроса")
                        .required(true)
                        .schema(new StringSchema()));
            }
            return operation;
        };
    }

    private static boolean isPostEndpoint(java.lang.reflect.Method method) {
        if (AnnotatedElementUtils.hasAnnotation(method, PostMapping.class)) {
            return true;
        }
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        if (mapping == null) {
            return false;
        }
        for (RequestMethod requestMethod : mapping.method()) {
            if (requestMethod == RequestMethod.POST) {
                return true;
            }
        }
        return false;
    }

    private static boolean isExcludedFromIdempotency(Class<?> beanType, java.lang.reflect.Method method) {
        String fullPath = resolveFullPath(beanType, method);
        return IDEMPOTENCY_EXCLUDED_PATHS.contains(fullPath);
    }

    private static boolean isLoginEndpoint(Class<?> beanType, java.lang.reflect.Method method) {
        return "/api/auth/login".equals(resolveFullPath(beanType, method));
    }

    private static String resolveFullPath(Class<?> beanType, java.lang.reflect.Method method) {
        RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(beanType, RequestMapping.class);
        RequestMapping methodMapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        String prefix = firstPath(classMapping);
        String suffix = firstPath(methodMapping);
        String combined = (prefix + suffix).replaceAll("//+", "/");
        return combined.endsWith("/") && combined.length() > 1
                ? combined.substring(0, combined.length() - 1)
                : combined;
    }

    private static String firstPath(RequestMapping mapping) {
        if (mapping == null) {
            return "";
        }
        String[] paths = mapping.path().length > 0 ? mapping.path() : mapping.value();
        return paths.length > 0 ? paths[0] : "";
    }
}