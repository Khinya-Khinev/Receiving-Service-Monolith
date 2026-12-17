---
name: spring-testing
description: Writes unit and slice tests (@WebMvcTest, @DataJpaTest) for Spring Boot services, REST controllers and repositories. Use when asked to write or fix Spring tests.
---

# 1. Define type of test

| triggers                                                               | refer to                               |
|------------------------------------------------------------------------|---------------------------------------|
  | Service, util, mapper (logic without spring - only java)               | `references/unit_tests.md`            |
  | `@RestController`, endpoints, validation, exception handling (Web MVC) | `references/rest_controller_slice.md` |
  | `@Repository`, JPA-запросы, `@Query` (JPA / JDBC)                      | `references/repository-slice.md`      |

## Step 2: General rules (apply to all test types)
- Name tests as `methodName_condition_expectedResult`
- Structure every test as Given / When / Then logically (without comments)
- Arranging data -> method that is tested call -> checking result  
- Don't use `@SpringBootTest` that spins up full context

### Linter & Sonar rules
- **`java:S5778` (single throwing invocation in lambda):** Inside `assertThatThrownBy(() -> ...)`, keep only the single method call under test; construct request DTOs and read getters (e.g. `worker.id()`, `new ScanRequest(...)`) into local variables before the lambda.
- **`java:S5838` (AssertJ dedicated assertions):** Prefer `assertThat(actual).hasToString(expected)` over `assertThat(actual.toString()).isEqualTo(expected)`, prefer `assertThat(map).containsEntry(key, value)` over `assertThat(map.get(key)).isEqualTo(value)`, and similarly prefer built-in AssertJ assertions (`isEmpty()`, `hasSize(...)`, `contains(...)`, `containsKey(...)`) over manual `.size()`/`.get(...)`/`.toString()` checks.
- **`java:S9016` (extract mock creation):** Never create mocks inline inside stubbing calls like `when(...).thenReturn(mock(Foo.class))`; extract every `mock(...)` into a local variable first.

## Step 3: Verify

After writing the tests, run them to make sure they pass (quote comma-separated class lists in PowerShell): 
```shell
./mvnw test "-Dtest=ClassName"
```