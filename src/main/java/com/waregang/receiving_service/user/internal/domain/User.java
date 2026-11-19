package com.waregang.receiving_service.user.internal.domain;

import com.waregang.receiving_service.common.internal.IdGenerator;
import com.waregang.receiving_service.user.Authority;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;
import java.util.stream.Collectors;

@Getter
@NoArgsConstructor(access = AccessLevel.PACKAGE)

@Entity
@Table(name = "users")
public class User implements UserDetails {
    @Id @Getter
    @Column(name = "id", nullable = false, updatable = false, unique = true, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "password", nullable = false)
    private String password;

    @Column(name = "nickname", nullable = false) @Getter
    private String nickname;

    @Column(name = "email", nullable = false, updatable = false, unique = true)
    private String email;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_authorities", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "authority")
    @Enumerated(EnumType.STRING)
    private Set<Authority> authorities = new HashSet<>();

    @Column(name = "warehouseId", nullable = false) @Getter
    private String warehouseId;

    private User(String nickname,
                 String email,
                 String warehouseId,
                 String encodedPassword,
                 Set<Authority> authorities
    ) {
        this.id = IdGenerator.generate();
        this.nickname = nickname;
        this.password = encodedPassword;
        this.email = email;
        this.authorities = authorities;
        this.warehouseId = warehouseId;
    }

    public static User createWorker(String nickname, String email, String warehouseId, String encodedPassword) {
        return new User(
                nickname,
                email,
                warehouseId,
                encodedPassword,
                Set.of(Authority.WORKER)
        );
    }

    public static User createManager(String nickname, String email, String warehouseId, String encodedPassword) {
        return new User(
                nickname,
                email,
                warehouseId,
                encodedPassword,
                Set.of(Authority.WORKER, Authority.MANAGER)
        );
    }

    public static User createAdmin(String nickname, String email, String warehouseId, String encodedPassword) {
        return new User(
                nickname,
                email,
                warehouseId,
                encodedPassword,
                Set.of(Authority.ADMIN, Authority.MANAGER)
        );
    }

    @Override
    public Set<SimpleGrantedAuthority> getAuthorities() {
        return authorities.stream()
                .map(authority -> new SimpleGrantedAuthority(authority.name()))
                .collect(Collectors.toSet());
    }

    @Override
    public String getPassword() {
        return this.password;
    }

    @Override
    public String getUsername() {
        return this.email;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User other)) return false;
        return this.id.equals(other.id);
    }
}
