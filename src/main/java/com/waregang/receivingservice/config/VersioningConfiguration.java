package com.waregang.receivingservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.accept.PathApiVersionResolver;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configures API version resolution via path segment at index 3, limited to
 * {@code /api/receiving-service/**} paths only. Unversioned 3-segment routes
 * ({@code /api/auth/login}, {@code /api/users/*}) are excluded by the path
 * predicate and fall back to the default version {@code "2"}.
 *
 * <p>Kept as a separate {@link WebMvcConfigurer} (not in {@link ApplicationConfiguration})
 * so that {@code @WebMvcTest} slices — which exclude beans requiring {@code DataSource}
 * or {@code RedisConnectionFactory} — still load API version resolution.
 */
@Configuration
public class VersioningConfiguration implements WebMvcConfigurer {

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
