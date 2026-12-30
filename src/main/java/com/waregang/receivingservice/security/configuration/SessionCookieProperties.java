package com.waregang.receivingservice.security.configuration;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "server.servlet.session.cookie")
public record SessionCookieProperties(
        @NotBlank @DefaultValue("APP_SESSION") String name,
        @DefaultValue("true") boolean isSecure
) {}
