package com.waregang.receiving_service.security.internal.exception;

import lombok.Getter;
import org.springframework.security.core.AuthenticationException;

@Getter
public class TokenExpiredException extends AuthenticationException {
    private final String reason;

    public TokenExpiredException(String msg, String reason) {
        super(msg);
        this.reason = reason;
    }

}
