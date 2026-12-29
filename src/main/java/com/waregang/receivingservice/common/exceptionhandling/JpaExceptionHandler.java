package com.waregang.receivingservice.common.exceptionhandling;

import com.khinya.exceptionhandling.application.AppException;
import com.khinya.exceptionhandling.application.ErrorCode;
import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import jakarta.persistence.OptimisticLockException;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceAware;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class JpaExceptionHandler implements MessageSourceAware {

    private final ObjectProvider<DatabaseExceptionTranslator> databaseExceptionTranslator;
    private @Nullable MessageSource messageSource;

    public JpaExceptionHandler(ObjectProvider<DatabaseExceptionTranslator> databaseExceptionTranslator) {
        this.databaseExceptionTranslator = databaseExceptionTranslator;
    }

    @Override
    public void setMessageSource(@NonNull MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    public ProblemDetail handleObjectOptimisticLockingFailureException(Exception exc) {
        log.warn("Optimistic lock conflict: {}", exc.getMessage());
        return buildProblemDetail(AppException.of(DatabaseErrorCode.OPTIMISTIC_LOCK_CONFLICT), null);
    }

    @ExceptionHandler({PessimisticLockingFailureException.class, CannotAcquireLockException.class})
    public ProblemDetail handlePessimisticLockingFailure(Exception exc) {
        log.warn("Pessimistic lock conflict: {}", exc.getMessage());
        return buildProblemDetail(AppException.of(DatabaseErrorCode.PESSIMISTIC_LOCK_CONFLICT), "Resource is locked by another operation");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException exc) {
        DatabaseExceptionTranslator translator = databaseExceptionTranslator.getIfAvailable();
        if (translator != null) {
            AppException translated = translator.translate(exc);
            String detail = translated.getErrorCode() == DatabaseErrorCode.CONSTRAINT_VIOLATION
                    ? "Database operation failed"
                    : null;
            return buildProblemDetail(translated, detail);
        }
        log.error("Database integrity violation (no translator bean available)", exc);
        return buildProblemDetail(AppException.of(DatabaseErrorCode.CONSTRAINT_VIOLATION), "Database operation failed");
    }

    private ProblemDetail buildProblemDetail(AppException appException, @Nullable String detail) {
        ErrorCode errorCode = appException.getErrorCode();
        String code = errorCode.getCode();
        String title = messageSource != null
                ? messageSource.getMessage(code, null, code, LocaleContextHolder.getLocale())
                : code;
        ProblemDetailResponse.ProblemBuilder builder = ProblemDetailResponse.of(errorCode.getHttpStatus(), code, title)
                .withAll(appException.getErrorContext());
        if (detail != null) {
            builder.detail(detail);
        }
        return builder.build();
    }
}
