package com.waregang.receiving_service.security.internal.domain;

import com.waregang.receiving_service.common.internal.IdGenerator;
import com.waregang.receiving_service.security.Authority;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;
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

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_authorities", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "authority")
    @Enumerated(EnumType.STRING)
    private Set<Authority> authorities = new HashSet<>();

    public static Credentials register(String email, String encodedPassword, Collection<Authority> authorities) {
        Credentials credentials = new Credentials();
        credentials.id = IdGenerator.generate();
        credentials.password = encodedPassword;
        credentials.email = email;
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
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Credentials other)) return false;
        return Objects.equals(this.id, other.id);
    }

//    private transient boolean isNew = true;
//
//    @Override
//    public boolean isNew() {
//        return this.isNew;
//    }
//
//    @PrePersist
//    private void prePersist() {
//        if (id == null) this.id = UUIDv7.randomUUID();
//    }
//
//    @PostLoad
//    private void postLoad() {
//        this.isNew = false;
//    }


}
