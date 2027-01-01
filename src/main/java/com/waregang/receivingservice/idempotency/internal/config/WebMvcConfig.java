package com.waregang.receivingservice.idempotency.internal.config;

import com.waregang.receivingservice.config.RequestLoggingInterceptor;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final IdempotencyInterceptor idempotencyInterceptor;
    private final RequestLoggingInterceptor requestLoggingInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(requestLoggingInterceptor);
        registry.addInterceptor(idempotencyInterceptor)
                .excludePathPatterns("/api/auth/login", "/api/auth/logout");
    }
}
