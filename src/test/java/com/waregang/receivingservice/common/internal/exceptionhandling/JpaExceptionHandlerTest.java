package com.waregang.receivingservice.common.internal.exceptionhandling;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.common.exceptionhandling.JpaExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JpaExceptionHandlerTest {

    @Test
    void handleDataIntegrityViolation_withTranslatorBean_rendersTranslatedErrorCodeAndTitle() {
        DatabaseExceptionTranslator translator = mock(DatabaseExceptionTranslator.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<DatabaseExceptionTranslator> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(translator);

        DataIntegrityViolationException exception = new DataIntegrityViolationException("duplicate");
        when(translator.translate(exception)).thenReturn(
                AppException.of(DatabaseErrorCode.CONSTRAINT_VIOLATION).with("constraintName", "uq_test")
        );

        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage("database.constraint-violation", Locale.getDefault(), "Resolved conflict title");

        JpaExceptionHandler handler = new JpaExceptionHandler(provider);
        handler.setMessageSource(messageSource);

        ProblemDetail detail = handler.handleDataIntegrityViolation(exception);

        assertThat(detail.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(detail.getTitle()).isEqualTo("Resolved conflict title");
        assertThat(detail.getProperties())
                .containsEntry("error_code", "database.constraint-violation")
                .containsEntry("constraintName", "uq_test");
    }

    @Test
    void handleDataIntegrityViolation_withoutTranslatorBean_fallsBackToGenericConstraintViolationCode() {
        @SuppressWarnings("unchecked")
        ObjectProvider<DatabaseExceptionTranslator> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        JpaExceptionHandler handler = new JpaExceptionHandler(provider);

        ProblemDetail detail = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("duplicate"));

        assertThat(detail.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(detail.getProperties()).containsEntry("error_code", "database.constraint-violation");
    }

    @Test
    void handleObjectOptimisticLockingFailureException_returnsNonNullOptimisticLockCode() {
        @SuppressWarnings("unchecked")
        ObjectProvider<DatabaseExceptionTranslator> provider = mock(ObjectProvider.class);
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage("database.optimistic-lock-conflict", Locale.getDefault(), "Concurrent modification conflict");

        JpaExceptionHandler handler = new JpaExceptionHandler(provider);
        handler.setMessageSource(messageSource);

        ProblemDetail detail = handler.handleObjectOptimisticLockingFailureException(
                new ObjectOptimisticLockingFailureException("Asn", "id-1")
        );

        assertThat(detail.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(detail.getTitle()).isEqualTo("Concurrent modification conflict");
        assertThat(detail.getProperties()).containsEntry("error_code", "database.optimistic-lock-conflict");
    }
}
