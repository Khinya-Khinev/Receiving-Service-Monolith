package com.waregang.receivingservice.testutils.security;

import com.waregang.receivingservice.security.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class WithMockUserPrincipalSecurityContextFactory
        implements WithSecurityContextFactory<WithMockUserPrincipal> {

    @Override
    public SecurityContext createSecurityContext(WithMockUserPrincipal annotation) {
        Set<SimpleGrantedAuthority> authorities = Arrays.stream(annotation.authorities())
                .map(authority -> new SimpleGrantedAuthority(authority.name()))
                .collect(Collectors.toSet());

        UserPrincipal principal = new UserPrincipal(
                UUID.randomUUID(),
                annotation.email(),
                annotation.warehouseId(),
                authorities
        );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
        return context;
    }
}
