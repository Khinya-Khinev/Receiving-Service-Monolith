package com.waregang.receiving_service.common.internal.idempotency;

import com.waregang.receiving_service.common.internal.infrastructure.RequestLoggingInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final IdempotencyInterceptor idempotencyInterceptor;
    private final RequestLoggingInterceptor requestLoggingInterceptor;

    /**
     * Registers {@link CachingFilter} at highest precedence so it wraps responses before Spring Security's
     * {@code FilterChainProxy} and {@code DispatcherServlet}.
     *
     * <p>Using {@link FilterRegistrationBean} instead of a bare {@code @Component Filter} ensures both
     * embedded servlet containers and {@code @AutoConfigureMockMvc} include the filter, while
     * {@code @WebMvcTest} slice tests exclude it automatically when excluding {@code WebMvcConfig}.
     */
    @Bean
    public FilterRegistrationBean<CachingFilter> cachingFilterRegistration() {
        FilterRegistrationBean<CachingFilter> registration = new FilterRegistrationBean<>(new CachingFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(requestLoggingInterceptor);
        registry.addInterceptor(idempotencyInterceptor)
                .excludePathPatterns("/api/auth/login");
    }
}
