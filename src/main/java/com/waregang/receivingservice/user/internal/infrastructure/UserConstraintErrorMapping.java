package com.waregang.receivingservice.user.internal.infrastructure;

import com.khinya.exceptionhandling.application.ErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.ConstraintErrorMapping;
import com.waregang.receivingservice.user.internal.domain.UserErrorCode;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
class UserConstraintErrorMapping implements ConstraintErrorMapping {

    private static final Map<String, ErrorCode> MAPPINGS = Map.of(
            "uq_users_email", UserErrorCode.USER_ALREADY_EXISTS,
            "uq_users_email_lower", UserErrorCode.USER_ALREADY_EXISTS
    );

    @Override
    public Map<String, ErrorCode> constraintErrorCodes() {
        return MAPPINGS;
    }
}
