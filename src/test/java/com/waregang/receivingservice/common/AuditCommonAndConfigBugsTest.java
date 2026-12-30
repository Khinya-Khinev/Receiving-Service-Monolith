package com.waregang.receivingservice.common;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.common.exceptionhandling.JpaExceptionHandler;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.config.OpenApiConfig;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.logging.LogFile;
import org.springframework.boot.logging.LoggingInitializationContext;
import org.springframework.boot.logging.logback.LogbackLoggingSystem;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Regression tests for audit findings M-1, M-8, M-13, M-14, M-15, M-17, and M-18
 * in {@code common} and {@code config}.
 */
class AuditCommonAndConfigBugsTest {

    // M-1: logback-spring.xml must not leave framework loggers at DEBUG under the prod profile.
    @Test
    void logbackConfig_prodProfile_doesNotLeaveFrameworkLoggersAtDebug() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        LoggingInitializationContext initContext = new LoggingInitializationContext(environment);
        LogbackLoggingSystem loggingSystem = new LogbackLoggingSystem(getClass().getClassLoader());
        loggingSystem.initialize(initContext, "classpath:logback-spring.xml", (LogFile) null);

        LoggerContext loggerContext = (LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory();
        assertThat(loggerContext.getLogger("org.springframework.security").getEffectiveLevel())
                .as("M-1: org.springframework.security must not log at DEBUG in prod")
                .isNotEqualTo(Level.DEBUG);
        assertThat(loggerContext.getLogger("org.hibernate.SQL").getEffectiveLevel())
                .as("M-1: org.hibernate.SQL must not log at DEBUG in prod")
                .isNotEqualTo(Level.DEBUG);
        assertThat(loggerContext.getLogger("org.springframework.web").getEffectiveLevel())
                .as("M-1: org.springframework.web must not log at DEBUG in prod")
                .isNotEqualTo(Level.DEBUG);
        assertThat(loggerContext.getLogger("org.springframework.transaction").getEffectiveLevel())
                .as("M-1: org.springframework.transaction must not log at DEBUG in prod")
                .isNotEqualTo(Level.DEBUG);
    }

    // M-8: OpenApiConfig must not add optional X-Idempotency-Key to GET, must mark it required on non-excluded POST,
    // and must document X-XSRF-TOKEN.
    @Test
    void openApiConfig_matchesActualSecurityAndIdempotencyContract() throws NoSuchMethodException {
        OpenApiConfig config = new OpenApiConfig();
        var customizer = config.idempotencyHeaderCustomizer();
        SampleController controller = new SampleController();

        HandlerMethod getHandler = new HandlerMethod(controller, SampleController.class.getMethod("list"));
        Operation getOp = customizer.customize(new Operation(), getHandler);
        assertThat(getOp.getParameters() == null ? List.of() : getOp.getParameters())
                .as("M-8: GET operations must not declare X-Idempotency-Key")
                .noneMatch(p -> "X-Idempotency-Key".equals(p.getName()));

        HandlerMethod postHandler = new HandlerMethod(controller, SampleController.class.getMethod("create"));
        Operation postOp = customizer.customize(new Operation(), postHandler);
        assertThat(postOp.getParameters())
                .as("M-8: non-excluded POST operations must mark X-Idempotency-Key required=true")
                .anySatisfy(p -> {
                    assertThat(p.getName()).isEqualTo("X-Idempotency-Key");
                    assertThat(p.getRequired()).isTrue();
                });

        OpenAPI openApi = config.customOpenAPI();
        assertThat(openApi.getComponents().getSecuritySchemes())
                .as("M-8: OpenAPI should document the X-XSRF-TOKEN CSRF header scheme")
                .anySatisfy((_, scheme) -> assertThat(scheme.getName()).isEqualTo("X-XSRF-TOKEN"));
    }

    // M-13: ProblemDetailResponse.RESERVED_KEYS silently drops "detail" passed via AppException.with("detail", ...).
    @Test
    void jpaExceptionHandler_untranslatedDataIntegrityViolation_setsDetailField() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        JpaExceptionHandler handler = new JpaExceptionHandler(beanFactory.getBeanProvider(DatabaseExceptionTranslator.class));
        DataIntegrityViolationException ex = new DataIntegrityViolationException("boom");

        ProblemDetail problem = handler.handleDataIntegrityViolation(ex);

        assertThat(problem.getDetail())
                .as("M-13: ProblemDetail.detail must not be silently dropped by RESERVED_KEYS")
                .isEqualTo("Database operation failed");
    }

    // M-14: Unmapped PostgreSQL constraint names must not be leaked to clients in ProblemDetail properties.
    @Test
    void jpaExceptionHandler_unmappedConstraint_doesNotLeakConstraintName() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("translator", new DatabaseExceptionTranslator(List.of()));
        JpaExceptionHandler handler = new JpaExceptionHandler(beanFactory.getBeanProvider(DatabaseExceptionTranslator.class));

        ConstraintViolationException cve = new ConstraintViolationException(
                "duplicate key value violates unique constraint",
                new SQLException("duplicate key", "23505"),
                "uq_internal_secret_column"
        );
        DataIntegrityViolationException ex = new DataIntegrityViolationException("constraint failed", cve);

        ProblemDetail problem = handler.handleDataIntegrityViolation(ex);

        assertThat(problem.getProperties())
                .as("M-14: internal DB constraint name must not be exposed to frontend clients")
                .doesNotContainKey("constraintName");
    }

    // M-15: JpaExceptionHandler should handle pessimistic lock / acquire lock failures explicitly instead of returning raw 500.
    @Test
    void jpaExceptionHandler_declaresHandlerForPessimisticLockingFailure() {
        boolean hasHandler = Arrays.stream(JpaExceptionHandler.class.getDeclaredMethods())
                .map(m -> m.getAnnotation(ExceptionHandler.class))
                .filter(ann -> ann != null)
                .flatMap(ann -> Arrays.stream(ann.value()))
                .anyMatch(type -> type.isAssignableFrom(PessimisticLockingFailureException.class));

        assertThat(hasHandler)
                .as("M-15: JpaExceptionHandler should explicitly handle PessimisticLockingFailureException")
                .isTrue();
    }

    // M-17: Nullable DB columns (gate_number, expected_arrival_date) are valid sort keys; CursorCodec.encode throws 500 on null.
    @Test
    void cursorCodec_encodeWithNullKeysetValue_supportsNullValues() {
        UUID id = UUID.randomUUID();
        Sort sort = Sort.by(Sort.Order.asc("gateNumber"), Sort.Order.asc("id"));

        assertThatCode(() -> CursorCodec.encode(sort, "hash", java.util.Arrays.asList(null, id), id))
                .as("M-17: CursorCodec.encode must handle null values for nullable sort columns")
                .doesNotThrowAnyException();
    }

    // M-18: CursorCodec.canonicalSort omits ignoreCase, so case-sensitive and case-insensitive sorts collide.
    @Test
    void cursorCodec_canonicalSort_distinguishesIgnoreCaseOrders() {
        Sort caseSensitive = Sort.by(Sort.Order.asc("vendorName"));
        Sort ignoreCase = Sort.by(Sort.Order.asc("vendorName").ignoreCase());

        assertThat(CursorCodec.canonicalSort(ignoreCase))
                .as("M-18: canonicalSort must include ignoreCase flag to avoid cursor/ORDER BY mismatch")
                .isNotEqualTo(CursorCodec.canonicalSort(caseSensitive));
    }

    @RequestMapping("/api/receiving-service/sample/2")
    static class SampleController {
        @GetMapping
        public void list() {}

        @PostMapping
        public void create() {}
    }
}
