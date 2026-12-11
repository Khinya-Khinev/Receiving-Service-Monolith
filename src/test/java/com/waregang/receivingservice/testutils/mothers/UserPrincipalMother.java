package com.waregang.receivingservice.testutils.mothers;

import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.UserPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Set;
import java.util.UUID;

public class UserPrincipalMother {

    public static UserPrincipal worker(String warehouseId) {
        return new UserPrincipal(
                UUID.randomUUID(),
                "test_worker@warehouse.com",
                warehouseId,
                Set.of(new SimpleGrantedAuthority(Authority.WORKER.name()))
        );
    }

    public static UserPrincipal manager(String warehouseId) {
        return new UserPrincipal(
                UUID.randomUUID(),
                "test_manager@warehouse.com",
                warehouseId,
                Set.of(new SimpleGrantedAuthority(Authority.MANAGER.name()), new SimpleGrantedAuthority(Authority.WORKER.name()))
        );
    }

    public static UserPrincipal managerOnly(String warehouseId) {
        return new UserPrincipal(
                UUID.randomUUID(),
                "test_manager_only@warehouse.com",
                warehouseId,
                Set.of(new SimpleGrantedAuthority(Authority.MANAGER.name()))
        );
    }

    public static UserPrincipal admin(String warehouseId) {
        return new UserPrincipal(
                UUID.randomUUID(),
                "test_admin@warehouse.com",
                warehouseId,
                Set.of(
                        new SimpleGrantedAuthority(Authority.ADMIN.name()),
                        new SimpleGrantedAuthority(Authority.MANAGER.name()),
                        new SimpleGrantedAuthority(Authority.WORKER.name())
                )
        );
    }
}
