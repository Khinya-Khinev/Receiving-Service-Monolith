package com.waregang.receiving_service.security;

import com.waregang.receiving_service.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receiving_service.security.internal.application.AuthService;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@Disabled
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthExceptionHandlingIT {

    private static final String LOGIN_URL = "/api/auth/login";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private AuthService authService;

    @Test
    void authenticate_badCredentials_returns401ProblemDetail() {
        when(authService.authenticate(any(AuthenticationRequest.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        var body = assertThat(mockMvcTester.post().with(csrf())
                .uri(LOGIN_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(givenJsonWithBadCredentials()))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson();

        body.extractingPath("$.type").isEqualTo("about:blank");
        body.extractingPath("$.title").isEqualTo("Authentication failed");
        body.extractingPath("$.status").isEqualTo(401);
        body.extractingPath("$.detail").isEqualTo("Bad credentials");
        body.extractingPath("$.instance").isEqualTo(LOGIN_URL);
        body.extractingPath("$.timestamp").isNotNull();
    }

    private String givenJsonWithBadCredentials() {
        AuthenticationRequest request = new AuthenticationRequest(
                "existing@gmail.com",
                "wrong_password"
        );
        return jsonMapper.writeValueAsString(request);
    }
}
