package com.waregang.receiving_service.user.api;

import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.security.configuration.SecurityConfiguration;
import com.waregang.receiving_service.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receiving_service.user.internal.api.UserController;
import com.waregang.receiving_service.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receiving_service.user.internal.application.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@Import(UserControllerTest.MethodSecurityTestConfig.class)
@WebMvcTest(controllers = UserController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        WebMvcConfig.class,
                        IdempotencyInterceptor.class,
                        SecurityConfiguration.class,
                        SessionAuthenticationLoggingFilter.class
                }
        ))
@WithMockUser(authorities = "ADMIN")
class UserControllerTest {

    private static final String BASE_URL = "/api/users";
    private static final String NICKNAME = "JohnDoe";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String EMAIL = "john@warehouse.com";
    private static final String PASSWORD = "strong-password";

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }

    @Autowired
    private MockMvcTester mockMvcTester;
    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private UserService userService;

    @Test
    void registerManager_validRequest_returns201() {
        RegisterUserRequest request = givenValidRequest();

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/managers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.CREATED);

        verify(userService).registerManager(request);
    }

    @Test
    void registerManager_invalidRequest_returns400() {
        RegisterUserRequest invalidRequest = new RegisterUserRequest("", "", "not-an-email", "");

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/managers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(invalidRequest))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(authorities = "WORKER")
    void registerManager_nonAdminUser_returns403() {
        RegisterUserRequest request = givenValidRequest();

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/managers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        verifyNoInteractions(userService);
    }

    @Test
    void registerWorker_validRequest_returns201() {
        RegisterUserRequest request = givenValidRequest();

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/workers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.CREATED);

        verify(userService).registerWorker(any(RegisterUserRequest.class));
    }

    @Test
    void registerWorker_invalidRequest_returns400() {
        RegisterUserRequest invalidRequest = new RegisterUserRequest("", "", "invalid", "");

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/workers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(invalidRequest))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(authorities = "MANAGER")
    void registerWorker_nonAdminUser_returns403() {
        RegisterUserRequest request = givenValidRequest();

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/workers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        verifyNoInteractions(userService);
    }

    private RegisterUserRequest givenValidRequest() {
        return new RegisterUserRequest(NICKNAME, WAREHOUSE_ID, EMAIL, PASSWORD);
    }
}
