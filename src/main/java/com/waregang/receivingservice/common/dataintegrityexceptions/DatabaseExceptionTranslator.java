package com.waregang.receivingservice.common.dataintegrityexceptions;

import com.khinya.exceptionhandling.application.AppException;
import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
public class DatabaseExceptionTranslator {

    private final Map<String, ErrorCode> constraintMapping;

    public DatabaseExceptionTranslator(List<ConstraintErrorMapping> mappings) {
        Map<String, ErrorCode> combined = new HashMap<>();
        for (ConstraintErrorMapping mapping : mappings) {
            mapping.constraintErrorCodes().forEach((constraint, errorCode) -> {
                String normalizedConstraint = normalizeConstraintName(constraint);
                ErrorCode existing = combined.put(normalizedConstraint, errorCode);
                if (existing != null) {
                    throw new IllegalStateException(
                            "Duplicate database constraint mapping for '%s': %s vs %s"
                                    .formatted(normalizedConstraint, existing, errorCode)
                    );
                }
            });
        }
        this.constraintMapping = Map.copyOf(combined);
    }

    public AppException translate(DataIntegrityViolationException exception) {
        ConstraintViolationException cve = findConstraintViolationException(exception);
        if (cve != null && cve.getConstraintName() != null && !cve.getConstraintName().isBlank()) {
            String rawConstraintName = cve.getConstraintName();
            ErrorCode errorCode = constraintMapping.get(normalizeConstraintName(rawConstraintName));
            if (errorCode != null) {
                log.warn("Translated database constraint violation '{}' -> {}", rawConstraintName, errorCode.getCode());
                return AppException.of(errorCode);
            }
            log.error("Unmapped database constraint violation: '{}'", rawConstraintName, exception);
            return AppException.of(DatabaseErrorCode.CONSTRAINT_VIOLATION);
        }
        log.error("Database integrity violation without constraint name", exception);
        return AppException.of(DatabaseErrorCode.CONSTRAINT_VIOLATION);
    }

    private static @Nullable ConstraintViolationException findConstraintViolationException(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof ConstraintViolationException cve) {
                return cve;
            }
        }
        return null;
    }

    private static String normalizeConstraintName(String constraintName) {
        String stripped = constraintName.replace("\"", "").trim().toLowerCase(Locale.ROOT);
        int lastDot = stripped.lastIndexOf('.');
        return lastDot >= 0 ? stripped.substring(lastDot + 1) : stripped;
    }
}
