package com.waregang.receivingservice.security.configuration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CorsPropertiesTest {

    @Test
    void isCredentialsConfigurationValid_credentialsDisabledOrNull_returnsTrueEvenWithWildcard() {
        CorsProperties disabled = new CorsProperties();
        disabled.setAllowCredentials(false);
        disabled.setAllowedOrigins(List.of("*"));

        CorsProperties unset = new CorsProperties();
        unset.setAllowCredentials(null);
        unset.setAllowedOrigins(List.of("*"));

        assertThat(disabled.isCredentialsConfigurationValid()).isTrue();
        assertThat(unset.isCredentialsConfigurationValid()).isTrue();
    }

    @Test
    void isCredentialsConfigurationValid_credentialsEnabledWithNullOrigins_returnsTrue() {
        CorsProperties props = new CorsProperties();
        props.setAllowCredentials(true);
        props.setAllowedOrigins(null);

        assertThat(props.isCredentialsConfigurationValid()).isTrue();
    }

    @Test
    void isCredentialsConfigurationValid_credentialsEnabledWithExplicitOrigins_returnsTrue() {
        CorsProperties props = new CorsProperties();
        props.setAllowCredentials(true);
        props.setAllowedOrigins(List.of("http://localhost:3000"));

        assertThat(props.isCredentialsConfigurationValid()).isTrue();
    }

    @Test
    void isCredentialsConfigurationValid_credentialsEnabledWithWildcardOrigin_returnsFalse() {
        CorsProperties props = new CorsProperties();
        props.setAllowCredentials(true);
        props.setAllowedOrigins(List.of("http://localhost:3000", "*"));

        assertThat(props.isCredentialsConfigurationValid()).isFalse();
    }
}
