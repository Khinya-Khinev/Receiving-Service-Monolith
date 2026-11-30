package com.waregang.receiving_service.security.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.security.Authority;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.security.configuration.SecurityConfiguration;
import com.waregang.receiving_service.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receiving_service.security.internal.api.AuthController;
import com.waregang.receiving_service.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receiving_service.security.internal.api.dto.LoginResponse;
import com.waregang.receiving_service.security.internal.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
@WebMvcTest(controllers = AuthController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        WebMvcConfig.class,
                        IdempotencyInterceptor.class,
                        SecurityConfiguration.class,
                        SessionAuthenticationLoggingFilter.class
                }
        ))
@WithMockUser
class AuthControllerTest {

    private static final String LOGIN_URL = "/api/auth/login";
    private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String EMAIL = "manager@warehouse.com";
    private static final String PASSWORD = "secret-password";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private AuthService authService;
    @MockitoBean private SecurityContextRepository securityContextRepository;

    @Test
    void login_validCredentials_returns200WithLoginResponseAndSavesSecurityContext() {
        AuthenticationRequest request = new AuthenticationRequest(EMAIL, PASSWORD);
        UserPrincipal principal = new UserPrincipal(
                USER_ID,
                EMAIL,
                WAREHOUSE_ID,
                Set.of(new SimpleGrantedAuthority(Authority.MANAGER.name()))
        );
        when(authService.authenticate(any(AuthenticationRequest.class))).thenReturn(principal);

        assertThat(mockMvcTester.post().with(csrf())
                .uri(LOGIN_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request)))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .convertTo(LoginResponse.class)
                .isEqualTo(new LoginResponse(USER_ID, EMAIL, WAREHOUSE_ID, List.of(Authority.MANAGER.name())));

        ArgumentCaptor<SecurityContext> contextCaptor = ArgumentCaptor.forClass(SecurityContext.class);
        verify(securityContextRepository).saveContext(
                contextCaptor.capture(),
                any(HttpServletRequest.class),
                any(HttpServletResponse.class)
        );
        assertThat(contextCaptor.getValue().getAuthentication())
                .isNotNull()
                .returns(principal, Authentication::getPrincipal);
    }

    @Test
    void login_badCredentials_returns401WithoutSavingSecurityContext() {
        AuthenticationRequest request = new AuthenticationRequest(EMAIL, "wrong-password");
        when(authService.authenticate(any(AuthenticationRequest.class)))
                .thenThrow(new BadCredentialsException("Invalid credentials"));

        mockMvcTester.post().with(csrf())
                .uri(LOGIN_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(securityContextRepository);
    }
}
