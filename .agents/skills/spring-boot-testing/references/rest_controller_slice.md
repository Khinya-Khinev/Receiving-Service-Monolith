# REST controller slice tests (@WebMvcTest)

Use for `@RestController` classes. The service layer is mocked; only the web
layer, validation, security and exception handling are real.

## Class skeleton

```java
@ActiveProfiles("test")
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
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
@WithMockUser
class UserControllerTest {

    private static final Long USER_ID = 1L;
    private static final Long NON_EXISTENT_USER_ID = 999L;
    private static final String BASE_URL = "/api/v1/users";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;          // tools.jackson.databind.json.JsonMapper

    @MockitoBean private UserService userService;

    @BeforeEach // here set context if controller uses UserPrincipal
    void setSecurityContext() {
        UserPrincipal principal = new UserPrincipal(
                USER_ID, List.of(new SimpleGrantedAuthority("USER")));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
    }
    // ...
}
```

Required imports (Spring Boot 4 / Jackson 3):

```java
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
```

Do NOT use `@MockBean`, `MockMvc` with `perform(...)`, or `com.fasterxml.jackson.*`.

## Rules

- Use `MockMvcTester` with AssertJ-style assertions.
- Always add `.with(csrf())` to POST, PATCH, PUT and DELETE requests.
- Keep test data (name, number etc.) in `private static final` constants.
- Mock the service with `when(...).thenReturn(...)`. Use `any(X.class)` for request
  bodies and `eq(...)` for values that matter. Don't mix raw values and matchers
  in one call.
- Serialize request bodies with `jsonMapper.writeValueAsString(givenValidXRequest())`.
- Build request and response DTOs in private `given*` helpers at the bottom.

## What to cover per endpoint

- that status for happy path is accurate
- Create: `201` and the `Location` header (`.hasHeader("Location", ...)`)
- Validation failure: `400` and `ProblemDetail` fields (`$.title`, `$.error_code`, `$.detail`) match accurately.
- Invalid path/query params (negative id, too-long string): `400`, service never called.

## Assertion styles (both are used, pick one per test)

Fluent (simple checks):

```java
mockMvcTester.get().uri(BASE_URL + "/{userId}/" + USER_ID)
        .assertThat()
        .hasStatus(HttpStatus.OK)
        .bodyJson()
        .extractingPath("$.id").isEqualTo(1);
```

Wrapped in `assertThat(...)` (when you need to keep `body` for several assertions):

```java
var body = assertThat(mockMvcTester.get().uri(BASE_URL + "/{userId}", NON_EXISTENT_USER_ID))
        .hasStatus(HttpStatus.NOT_FOUND)
        .bodyJson();

body.extractingPath("$.status").isEqualTo(404);
```

`assertThat` here is `org.assertj.core.api.Assertions.assertThat`.


