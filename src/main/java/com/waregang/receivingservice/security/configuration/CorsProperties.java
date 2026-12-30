package com.waregang.receivingservice.security.configuration;

import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "app.security.cors")
public class CorsProperties {
    private List<String> allowedOrigins;
    private List<String> allowedMethods;
    private List<String> allowedHeaders;
    private Boolean allowCredentials;
    private Long maxAge;

    @AssertTrue(message = "CORS allowed-origins must not contain '*' when allow-credentials is true")
    public boolean isCredentialsConfigurationValid() {
        return !Boolean.TRUE.equals(allowCredentials)
                || allowedOrigins == null
                || !allowedOrigins.contains("*");
    }
}
