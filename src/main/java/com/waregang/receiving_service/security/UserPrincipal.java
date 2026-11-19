package com.waregang.receiving_service.security;

import com.waregang.receiving_service.user.internal.domain.User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Set;
import java.util.UUID;

public record UserPrincipal(
        UUID id,
        String nickname,
        String username,
        String warehouseId,
        Set<SimpleGrantedAuthority> authorities
) {
    public static UserPrincipal from(User user) {
        return new UserPrincipal(
                user.getId(),
                user.getNickname(),
                user.getEmail(),
                user.getWarehouseId(),
                user.getAuthorities()
        );
    }
}
