package com.waregang.receiving_service.user.internal.domain;

import com.waregang.receiving_service.common.internal.IdGenerator;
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

    @Column(name = "warehouseId", nullable = false) @Getter
    private String warehouseId;

    private User(String nickname,
                 String email,
                 String warehouseId
    ) {
        this.id = IdGenerator.generate();
        this.nickname = nickname;
        this.email = email;
        this.warehouseId = warehouseId;
    }

    public static User create(String nickname, String email, String warehouseId) {
        return new User(
                nickname,
                email,
                warehouseId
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
