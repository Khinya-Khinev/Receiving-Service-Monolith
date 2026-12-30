package com.waregang.receivingservice.security.internal.domain;

import com.waregang.receivingservice.common.IdGenerator;
import com.waregang.receivingservice.security.Authority;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;

@NoArgsConstructor(access = AccessLevel.PACKAGE)
@Entity
@Table(name = "credentials")
public class Credentials implements UserDetails
        //, Persistable<UUID>
{

    @Id
    @Getter
    @Column(name = "id", nullable = false, updatable = false, unique = true, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "password", nullable = false)
    private String password;

    @Getter
    @Column(name = "email", nullable = false, updatable = false, unique = true)
    private String email;

    @Getter
    @Column(name = "warehouse_id", nullable = false)
    private String warehouseId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Getter
    @Column(name = "locked", nullable = false)
    private boolean locked = false;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_authorities", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "authority")
    @Enumerated(EnumType.STRING)
    private Set<Authority> authorities = new HashSet<>();

    public static Credentials register(String email, String encodedPassword, String warehouseId, Collection<Authority> authorities) {
        return register(IdGenerator.generate(), email, encodedPassword, warehouseId, authorities);
    }

    public static Credentials register(UUID id, String email, String encodedPassword, String warehouseId, Collection<Authority> authorities) {
        Credentials credentials = new Credentials();
        credentials.id = Objects.requireNonNull(id, "id must not be null");
        credentials.password = encodedPassword;
        credentials.email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        credentials.warehouseId = warehouseId;
        credentials.authorities = new HashSet<>(authorities);
        return credentials;
    }

    @Override
    public List<SimpleGrantedAuthority> getAuthorities() {
        return authorities.stream()
                .map(a -> new SimpleGrantedAuthority(a.name()))
                .toList();
    }

    @Override
    public String getPassword() {
        return this.password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Credentials other)) return false;
        return Objects.equals(this.id, other.id);
    }
}
