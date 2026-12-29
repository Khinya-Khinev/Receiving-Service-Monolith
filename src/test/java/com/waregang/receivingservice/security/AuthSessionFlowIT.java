package com.waregang.receivingservice.security;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.security.HttpTestUtils;
import com.waregang.receivingservice.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receivingservice.user.internal.application.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
@TestPropertySource(properties = "server.servlet.session.cookie.name=APP_SESSION")
class AuthSessionFlowIT extends BaseIT {

    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private UserService userService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @Test
    void unauthenticatedGet_protectedEndpoint_returns401() {
        mockMvcTester.get()
                .uri("/api/receiving-service/goods-receipts/v2")
                .assertThat()
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void login_validManager_issuesSessionCookieAndEnforcesCsrfOnSubsequentPost() {
        String email = "mgr-" + UUID.randomUUID() + "@warehouse.com";
        String password = "secret-password";
        userService.registerManager(new RegisterUserRequest("Manager", WAREHOUSE_ID, email, password));

        MvcTestResult loginResult = mockMvcTester.post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(new AuthenticationRequest(email, password)))
                .exchange();

        assertThat(loginResult).hasStatus(HttpStatus.OK);
        assertThat(loginResult).bodyJson().extractingPath("$.email").isEqualTo(email);

        // MockMvc skips EmbeddedWebServerConfiguration, so Spring Session uses its default "SESSION" cookie name here
        // (real Tomcat binds server.servlet.session.cookie.name=APP_SESSION, verified in AuditSecurityBugsIT).
        Cookie sessionCookie = loginResult.getResponse().getCookie("SESSION");
        assertThat(sessionCookie).isNotNull();

        String lpn = "PAL-" + UUID.randomUUID().toString().substring(0, 6);
        String validAsnPayload = jsonMapper.writeValueAsString(new CreateAsnRequest(
                "EXT-" + UUID.randomUUID(),
                "ASN-" + UUID.randomUUID(),
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-1", 1L))
        ));

        // Authenticated GET succeeds with the session cookie stored in Redis from /api/auth/login
        mockMvcTester.get()
                .uri("/api/receiving-service/goods-receipts/v2")
                .cookie(sessionCookie)
                .assertThat()
                .hasStatus(HttpStatus.OK);

        // Authenticated POST without CSRF token must be rejected with 403
        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .cookie(sessionCookie)
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(validAsnPayload)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        // Authenticated POST with CSRF token + X-Idempotency-Key succeeds with 201
        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .cookie(sessionCookie)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(validAsnPayload)
                .assertThat()
                .hasStatus(HttpStatus.CREATED);

        // Authenticated GET /api/auth/me returns the logged-in user
        mockMvcTester.get()
                .uri("/api/auth/me")
                .cookie(sessionCookie)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.email")
                .isEqualTo(email);

        // POST /api/auth/logout without CSRF token is rejected with 403
        mockMvcTester.post()
                .uri("/api/auth/logout")
                .cookie(sessionCookie)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        // POST /api/auth/logout with CSRF token (and without X-Idempotency-Key) returns 204 and expires cookie
        MvcTestResult logoutResult = mockMvcTester.post()
                .uri("/api/auth/logout")
                .cookie(sessionCookie)
                .with(csrf())
                .exchange();

        assertThat(logoutResult).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(logoutResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .anySatisfy(cookie -> assertThat(cookie)
                        .contains("APP_SESSION=")
                        .contains("Max-Age=0"));

        // Follow-up GET /api/auth/me with invalidated session returns 401
        mockMvcTester.get()
                .uri("/api/auth/me")
                .cookie(sessionCookie)
                .assertThat()
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void me_unauthenticated_returns401() {
        mockMvcTester.get()
                .uri("/api/auth/me")
                .assertThat()
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void registerWorker_adminSucceedsAndManagerDenied403() {
        UserPrincipal admin = UserPrincipalMother.admin(WAREHOUSE_ID);
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String payload = jsonMapper.writeValueAsString(new RegisterUserRequest(
                "Worker", WAREHOUSE_ID, "w-" + UUID.randomUUID() + "@warehouse.com", "strong-password"
        ));

        mockMvcTester.post()
                .uri("/api/users/workers")
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        mockMvcTester.post()
                .uri("/api/users/workers")
                .with(HttpTestUtils.asUser(admin))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus(HttpStatus.CREATED);
    }
}
