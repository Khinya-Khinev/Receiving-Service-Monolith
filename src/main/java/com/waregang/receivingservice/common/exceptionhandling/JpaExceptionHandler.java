package com.waregang.receivingservice.common.exceptionhandling;

import com.khinya.exceptionhandling.application.AppException;
import com.khinya.exceptionhandling.application.ErrorCode;
import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceAware;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleObjectOptimisticLockingFailureException(ObjectOptimisticLockingFailureException exc) {
        return buildProblemDetail(AppException.of(DatabaseErrorCode.OPTIMISTIC_LOCK_CONFLICT));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException exc) {
        DatabaseExceptionTranslator translator = databaseExceptionTranslator.getIfAvailable();
        AppException translated = translator != null
                ? translator.translate(exc)
                : AppException.of(DatabaseErrorCode.CONSTRAINT_VIOLATION)
                        .with("detail", "Database operation failed");
        return buildProblemDetail(translated);
    }

    private ProblemDetail buildProblemDetail(AppException appException) {
        ErrorCode errorCode = appException.getErrorCode();
        String code = errorCode.getCode();
        String title = messageSource != null
                ? messageSource.getMessage(code, null, code, LocaleContextHolder.getLocale())
                : code;
        return ProblemDetailResponse.of(errorCode.getHttpStatus(), code, title)
                .withAll(appException.getErrorContext())
                .build();
    }
}
