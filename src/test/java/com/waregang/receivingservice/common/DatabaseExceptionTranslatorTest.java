package com.waregang.receivingservice.common;

import com.khinya.exceptionhandling.application.AppException;
import com.khinya.exceptionhandling.application.ErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.ConstraintErrorMapping;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseExceptionTranslatorTest {

    private enum TestErrorCode implements ErrorCode {
        DUPLICATE_VALUE(HttpStatus.CONFLICT, "test.duplicate-value");

        private final HttpStatus httpStatus;
        private final String code;

        TestErrorCode(HttpStatus httpStatus, String code) {
            this.httpStatus = httpStatus;
            this.code = code;
        }

        @Override
        public HttpStatus getHttpStatus() {
            return httpStatus;
        }

        @Override
        public String getCode() {
            return code;
        }
    }

    @Test
    void constructor_duplicateConstraintAcrossModules_throwsIllegalStateException() {
        List<ConstraintErrorMapping> conflictingMappings = List.of(
                () -> Map.of("uq_shared_name", TestErrorCode.DUPLICATE_VALUE),
                () -> Map.of("UQ_SHARED_NAME", DatabaseErrorCode.CONSTRAINT_VIOLATION)
        );

        assertThatThrownBy(() -> new DatabaseExceptionTranslator(conflictingMappings))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("uq_shared_name");
    }

    @Test
    void translate_nestedConstraintViolationUnderRootSqlException_returnsMappedErrorCode() {
        DatabaseExceptionTranslator translator = new DatabaseExceptionTranslator(List.of(
                () -> Map.of("uq_users_email", TestErrorCode.DUPLICATE_VALUE)
        ));
        SQLException sqlRootCause = new SQLException("duplicate key value violates unique constraint");
        ConstraintViolationException hibernateViolation = new ConstraintViolationException(
                "could not execute statement",
                sqlRootCause,
                "public.\"uq_users_email\""
        );
        DataIntegrityViolationException exception = new DataIntegrityViolationException("insert failed", hibernateViolation);

        AppException result = translator.translate(exception);

        assertThat(result.getErrorCode()).isEqualTo(TestErrorCode.DUPLICATE_VALUE);
        assertThat(result.getErrorContext()).isEmpty();
    }

    @Test
    void translate_unmappedConstraintName_returnsGenericConstraintViolationWithConstraintName() {
        DatabaseExceptionTranslator translator = new DatabaseExceptionTranslator(List.of());
        ConstraintViolationException hibernateViolation = new ConstraintViolationException(
                "constraint failed",
                new SQLException("unique error"),
                "uq_unmapped_constraint"
        );
        DataIntegrityViolationException exception = new DataIntegrityViolationException("insert failed", hibernateViolation);

        AppException result = translator.translate(exception);

        assertThat(result.getErrorCode()).isEqualTo(DatabaseErrorCode.CONSTRAINT_VIOLATION);
        assertThat(result.getErrorContext()).containsEntry("constraintName", "uq_unmapped_constraint");
    }

    @Test
    void translate_withoutConstraintViolationCause_returnsGenericConstraintViolationWithDetail() {
        DatabaseExceptionTranslator translator = new DatabaseExceptionTranslator(List.of());
        DataIntegrityViolationException exception = new DataIntegrityViolationException("not-null constraint", new SQLException("null"));

        AppException result = translator.translate(exception);

        assertThat(result.getErrorCode()).isEqualTo(DatabaseErrorCode.CONSTRAINT_VIOLATION);
        assertThat(result.getErrorContext()).containsEntry("detail", "Database operation failed");
    }
}
