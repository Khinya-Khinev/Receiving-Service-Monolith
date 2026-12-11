package com.waregang.receivingservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.accept.PathApiVersionResolver;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Kept as a separate Java {@link WebMvcConfigurer} instead of {@code spring.mvc.apiversion.use.path-segment: 3}
 * in {@code application.yaml} because Spring Boot 4.2's YAML property has no path-predicate option and
 * applies segment-3 extraction globally—causing unversioned 3-segment routes ({@code /api/auth/login},
 * {@code /api/users/*}) to fail with {@code InvalidApiVersionException: No path segment at index 3}.
 * Keeping this separate from {@code WebMvcConfig} also ensures {@code @WebMvcTest} slices (which exclude
 * {@code WebMvcConfig}) still load API version resolution.
 */
@Configuration
public class ApiVersionConfig implements WebMvcConfigurer {

    private static final int PATH_SEGMENT_INDEX = 3;
    private static final String RECEIVING_SERVICE_PREFIX = "/api/receiving-service/";

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer.useVersionResolver(new PathApiVersionResolver(
                PATH_SEGMENT_INDEX,
                path -> path.pathWithinApplication().value().startsWith(RECEIVING_SERVICE_PREFIX)
        ));
    }
}
