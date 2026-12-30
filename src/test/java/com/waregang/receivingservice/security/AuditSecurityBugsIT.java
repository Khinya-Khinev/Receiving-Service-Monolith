package com.waregang.receivingservice.security;

import com.redis.testcontainers.RedisContainer;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receivingservice.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receivingservice.user.internal.application.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full-stack HTTP + real Redis + real PostgreSQL regression tests for audit findings:
 * C-1, C-2, C-3, C-5, M-2, M-3, M-4, M-5, M-17, and M-40.
 * <p>
 * Uses {@code RestClient} directly against {@code RANDOM_PORT} so MockHttpSession and {@code .with(csrf())}
 * cannot mask real Redis session serialization or CSRF cookie bugs.
 */
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.servlet.session.cookie.name=APP_SESSION",
                "server.servlet.session.cookie.same-site=lax"
        }
)
class AuditSecurityBugsIT {

    @ServiceConnection
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg19").asCompatibleSubstituteFor("postgres")
    )
            .withDatabaseName("test_db")
            .withUsername("test")
            .withPassword("test");

    @ServiceConnection
    private static final RedisContainer redis = new RedisContainer(
            DockerImageName.parse("redis:7.4-alpine")
    );

    static {
        postgres.start();
        redis.start();
    }

    @LocalServerPort
    private int port;
    @Autowired
    private org.springframework.context.ApplicationContext applicationContext;
    @Autowired
    private UserService userService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean
    private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    private RestClient client() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(_ -> true, (_, _) -> {
                })
                .build();
    }

    // C-1b: pom.xml depends on spring-session-data-redis (not spring-boot-starter-session-data-redis)
    // and RedisSessionConfig lacks @EnableRedisHttpSession, so Spring Session Redis is never activated
    // and the app silently falls back to Tomcat in-memory sessions.
    @Test
    void springSessionRedis_filterIsRegisteredInContext() {
        assertThat(applicationContext.getBeanNamesForType(
                org.springframework.session.web.http.SessionRepositoryFilter.class))
                .as("C-1b: Spring Session Redis SessionRepositoryFilter must be registered (currently missing -> Tomcat in-memory sessions)")
                .isNotEmpty();
    }

    // C-1: RedisSessionConfig uses default ObjectMapper without SecurityJacksonModules/default typing,
    // so SecurityContext deserializes as LinkedHashMap instead of SecurityContext.
    @Test
    void redisSessionSerializer_roundTripsSecurityContext() {
        var serializer = new com.waregang.receivingservice.security.configuration.RedisSessionConfig()
                .springSessionDefaultRedisSerializer();
        var principal = new UserPrincipal(
                UUID.randomUUID(),
                "mgr@warehouse.com",
                "WH-001",
                java.util.Set.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("MANAGER"))
        );
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                principal, null, principal.authorities());
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);

        byte[] serialized = serializer.serialize(context);
        Object deserialized = serializer.deserialize(serialized);

        assertThat(deserialized)
                .as("C-1: Redis session serializer must deserialize back to SecurityContext, not LinkedHashMap")
                .isInstanceOf(org.springframework.security.core.context.SecurityContext.class);
    }

    // C-1 (end-to-end): subsequent GET /api/auth/me with APP_SESSION cookie must return 200.
    @Test
    void login_realHttpAndRedis_subsequentMeReturns200() {
        String email = uniqueEmail("c1");
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", email, password));

        ResponseEntity<String> loginRes = login(email, password);
        assertThat(loginRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        String sessionCookie = extractCookiePair(loginRes.getHeaders(), "APP_SESSION");
        assertThat(sessionCookie).isNotNull();

        ResponseEntity<String> meRes = client().get()
                .uri("/api/auth/me")
                .header(HttpHeaders.COOKIE, sessionCookie)
                .retrieve()
                .toEntity(String.class);

        assertThat(meRes.getStatusCode())
                .as("C-1: subsequent GET /api/auth/me with real Redis APP_SESSION cookie must return 200, not 401")
                .isEqualTo(HttpStatus.OK);
    }

    // C-2: Deferred CsrfToken is never materialized via getToken(), so XSRF-TOKEN cookie is never emitted.
    @Test
    void login_realHttp_emitsXsrfTokenCookie() {
        String email = uniqueEmail("c2");
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", email, password));

        ResponseEntity<String> loginRes = login(email, password);
        assertThat(loginRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        String xsrfCookie = extractCookiePair(loginRes.getHeaders(), "XSRF-TOKEN");

        assertThat(xsrfCookie)
                .as("C-2: POST /api/auth/login must emit XSRF-TOKEN cookie for SPA clients")
                .isNotNull();
    }

    // M-4: CookieCsrfTokenRepository does not set SameSite=Lax on XSRF-TOKEN cookie.
    @Test
    void xsrfCookie_realHttp_hasSameSiteLax() {
        String email = uniqueEmail("m4");
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", email, password));

        ResponseEntity<String> loginRes = login(email, password);
        List<String> setCookies = loginRes.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE);
        String sessionCookie = extractCookiePair(loginRes.getHeaders(), "APP_SESSION");

        ResponseEntity<String> meRes = client().get()
                .uri("/api/auth/me")
                .header(HttpHeaders.COOKIE, sessionCookie != null ? sessionCookie : "")
                .retrieve()
                .toEntity(String.class);
        List<String> allSetCookies = new java.util.ArrayList<>(setCookies);
        allSetCookies.addAll(meRes.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE));

        assertThat(allSetCookies)
                .as("M-4: XSRF-TOKEN cookie must be emitted with SameSite=Lax")
                .anySatisfy(c -> assertThat(c).contains("XSRF-TOKEN=").containsIgnoringCase("SameSite=Lax"));
    }

    // C-5: AuthController.login writes SecurityContext directly without changeSessionId(), causing session fixation.
    @Test
    void login_withExistingSession_rotatesSessionId() {
        String email = uniqueEmail("c5");
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", email, password));

        ResponseEntity<String> firstLogin = login(email, password);
        String firstSession = extractCookiePair(firstLogin.getHeaders(), "APP_SESSION");
        assertThat(firstSession).isNotNull();

        ResponseEntity<String> secondLogin = client().post()
                .uri("/api/auth/login")
                .header(HttpHeaders.COOKIE, firstSession)
                .contentType(MediaType.APPLICATION_JSON)
                .body(jsonMapper.writeValueAsString(new AuthenticationRequest(email, password)))
                .retrieve()
                .toEntity(String.class);

        String secondSession = extractCookiePair(secondLogin.getHeaders(), "APP_SESSION");
        assertThat(secondSession)
                .as("C-5: login with an existing session must rotate APP_SESSION ID to prevent session fixation")
                .isNotNull()
                .isNotEqualTo(firstSession);
    }

    // M-2: /actuator/health must be accessible without authentication for container/LB probes.
    @Test
    void actuatorHealth_unauthenticated_returns200() {
        ResponseEntity<String> res = client().get()
                .uri("/actuator/health")
                .retrieve()
                .toEntity(String.class);

        assertThat(res.getStatusCode())
                .as("M-2: /actuator/health must be permitted without login (not 401)")
                .isEqualTo(HttpStatus.OK);
    }

    // M-3: Logout cookie clearing omits SameSite=Lax on APP_SESSION and does not clear XSRF-TOKEN.
    @Test
    void logout_realHttp_clearsXsrfTokenAndIncludesSameSiteOnAppSession() {
        String email = uniqueEmail("m3");
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", email, password));

        ResponseEntity<String> loginRes = login(email, password);
        String sessionCookie = extractCookiePair(loginRes.getHeaders(), "APP_SESSION");
        String xsrfCookie = extractCookiePair(loginRes.getHeaders(), "XSRF-TOKEN");
        String xsrfValue = xsrfCookie != null ? xsrfCookie.substring("XSRF-TOKEN=".length()) : "missing";
        String cookieHeader = xsrfCookie != null ? sessionCookie + "; " + xsrfCookie : sessionCookie;

        ResponseEntity<String> logoutRes = client().post()
                .uri("/api/auth/logout")
                .header(HttpHeaders.COOKIE, cookieHeader)
                .header("X-XSRF-TOKEN", xsrfValue)
                .retrieve()
                .toEntity(String.class);

        List<String> setCookies = logoutRes.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE);
        assertThat(setCookies)
                .as("M-3: logout must expire APP_SESSION with SameSite=Lax")
                .anySatisfy(c -> assertThat(c).contains("APP_SESSION=").contains("Max-Age=0").containsIgnoringCase("SameSite=Lax"))
                .as("M-3: logout must also expire XSRF-TOKEN cookie")
                .anySatisfy(c -> assertThat(c).contains("XSRF-TOKEN=").containsAnyOf("Max-Age=0", "1970"));
    }

    // M-5: Case-insensitive email login fails because email is never normalized.
    @Test
    void login_differentEmailCase_returns200() {
        String lowerEmail = uniqueEmail("m5").toLowerCase();
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", lowerEmail, password));

        ResponseEntity<String> res = login(lowerEmail.toUpperCase(), password);

        assertThat(res.getStatusCode())
                .as("M-5: email lookup on login should be case-insensitive")
                .isEqualTo(HttpStatus.OK);
    }

    // M-40: users.id and credentials.id are generated independently and do not match.
    @Test
    void registerWorker_userIdMatchesCredentialsId() {
        String email = uniqueEmail("m40");
        userService.registerWorker(new RegisterUserRequest("Worker", "WH-001", email, "strong-password"));

        UUID userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        UUID credentialsId = jdbcTemplate.queryForObject("SELECT id FROM credentials WHERE email = ?", UUID.class, email);

        assertThat(credentialsId)
                .as("M-40: credentials.id must match users.id so UserPrincipal.id() maps to the user profile")
                .isEqualTo(userId);
    }

    // C-3: Global X-Idempotency-Key leaks Manager's cached 201 response to Worker in bypass of @PreAuthorize.
    // Note: Also depends on C-1/C-2 when calling via real HTTP; checks real HTTP response status.
    @Test
    void createAsn_sameIdempotencyKeyAcrossUsers_doesNotLeakResponseOrBypassPreAuthorize() {
        String managerEmail = uniqueEmail("c3-mgr");
        String workerEmail = uniqueEmail("c3-wrk");
        String password = "strong-password";
        userService.registerManager(new RegisterUserRequest("Manager", "WH-001", managerEmail, password));
        userService.registerWorker(new RegisterUserRequest("Worker", "WH-001", workerEmail, password));

        String sharedKey = "shared-key-" + UUID.randomUUID();
        String lpn = "PAL-" + UUID.randomUUID().toString().substring(0, 8);
        String payload = jsonMapper.writeValueAsString(new CreateAsnRequest(
                "EXT-" + UUID.randomUUID(),
                "ASN-" + UUID.randomUUID(),
                "WH-001",
                "Acme",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-1", 5L))
        ));

        ResponseEntity<String> mgrLogin = login(managerEmail, password);
        String mgrCookie = buildCookieHeader(mgrLogin.getHeaders());
        String mgrXsrf = extractCookieValue(mgrLogin.getHeaders(), "XSRF-TOKEN");

        ResponseEntity<String> mgrCreate = client().post()
                .uri("/api/receiving-service/asns/v2")
                .header(HttpHeaders.COOKIE, mgrCookie)
                .header("X-XSRF-TOKEN", mgrXsrf)
                .header("X-Idempotency-Key", sharedKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toEntity(String.class);
        assertThat(mgrCreate.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> wrkLogin = login(workerEmail, password);
        String wrkCookie = buildCookieHeader(wrkLogin.getHeaders());
        String wrkXsrf = extractCookieValue(wrkLogin.getHeaders(), "XSRF-TOKEN");

        ResponseEntity<String> wrkAttempt = client().post()
                .uri("/api/receiving-service/asns/v2")
                .header(HttpHeaders.COOKIE, wrkCookie)
                .header("X-XSRF-TOKEN", wrkXsrf)
                .header("X-Idempotency-Key", sharedKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toEntity(String.class);

        assertThat(wrkAttempt.getStatusCode())
                .as("C-3: WORKER reusing MANAGER's X-Idempotency-Key must receive 403, not MANAGER's cached 201")
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    private ResponseEntity<String> login(String email, String password) {
        return client().post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(jsonMapper.writeValueAsString(new AuthenticationRequest(email, password)))
                .retrieve()
                .toEntity(String.class);
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@warehouse.com";
    }

    private static String extractCookiePair(HttpHeaders headers, String name) {
        String prefix = name + "=";
        return headers.getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith(prefix))
                .map(c -> c.split(";", 2)[0])
                .findFirst()
                .orElse(null);
    }

    private static String extractCookieValue(HttpHeaders headers, String name) {
        String pair = extractCookiePair(headers, name);
        return pair != null ? pair.substring(name.length() + 1) : "";
    }

    private static String buildCookieHeader(HttpHeaders headers) {
        String session = extractCookiePair(headers, "APP_SESSION");
        String xsrf = extractCookiePair(headers, "XSRF-TOKEN");
        if (session != null && xsrf != null) {
            return session + "; " + xsrf;
        }
        return session != null ? session : (xsrf != null ? xsrf : "");
    }
}
