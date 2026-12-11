package com.waregang.receivingservice.testutils.security;

import com.waregang.receivingservice.security.Authority;
import org.springframework.security.test.context.support.WithSecurityContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@WithSecurityContext(factory = WithMockUserPrincipalSecurityContextFactory.class)
public @interface WithMockUserPrincipal {

    Authority[] authorities() default {Authority.WORKER};

    String warehouseId() default "WH-001";

    String email() default "test_user@warehouse.com";
}
