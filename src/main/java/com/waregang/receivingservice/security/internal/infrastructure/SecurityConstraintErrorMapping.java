package com.waregang.receivingservice.security.internal.infrastructure;

import com.khinya.exceptionhandling.application.ErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.ConstraintErrorMapping;
import com.waregang.receivingservice.security.internal.domain.SecurityErrorCode;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
class SecurityConstraintErrorMapping implements ConstraintErrorMapping {

    private static final Map<String, ErrorCode> MAPPINGS = Map.of(
            "uq_credentials_email", SecurityErrorCode.CREDENTIALS_ALREADY_EXISTS,
            "uq_credentials_email_lower", SecurityErrorCode.CREDENTIALS_ALREADY_EXISTS
    );

    @Override
    public Map<String, ErrorCode> constraintErrorCodes() {
        return MAPPINGS;
    }
}
