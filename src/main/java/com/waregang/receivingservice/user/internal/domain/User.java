package com.waregang.receivingservice.user.internal.domain;

import com.waregang.receivingservice.common.IdGenerator;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.*;

@Getter
@NoArgsConstructor(access = AccessLevel.PACKAGE)

@Entity
@Table(name = "users")
public class User {
    @Id @Getter
    @Column(name = "id", nullable = false, updatable = false, unique = true, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "nickname", nullable = false) @Getter
    private String nickname;

    @Column(name = "email", nullable = false, updatable = false, unique = true)
    private String email;

    private User(String nickname,
                 String email
    ) {
        this.id = IdGenerator.generate();
        this.nickname = nickname;
        this.email = normalizeEmail(email);
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public static User create(String nickname, String email) {
        return new User(
                nickname,
                email
        );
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
