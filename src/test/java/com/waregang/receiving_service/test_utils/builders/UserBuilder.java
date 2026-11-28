package com.waregang.receiving_service.test_utils.builders;

import com.waregang.receiving_service.user.internal.domain.User;
import java.util.UUID;

public class UserBuilder {
    private String nickname = "TestUser";
    private String email = "test@warehouse.com";
    private String warehouseId = "WH-001";

    public static UserBuilder aUser() {
        return new UserBuilder();
    }

    public UserBuilder withNickname(String nickname) {
        this.nickname = nickname;
        return this;
    }

    public UserBuilder withEmail(String email) {
        this.email = email;
        return this;
    }

    public UserBuilder withWarehouseId(String warehouseId) {
        this.warehouseId = warehouseId;
        return this;
    }

    public User build() {
        return User.create(this.nickname, this.email, this.warehouseId);
    }

    // Если нужно создать User с конкретным ID (для тестов с предопределенным ID)
    // В реальности ID генерируется внутри, но мы можем использовать рефлексию только для установки ID
    public User buildWithId(UUID id) {
        User user = build();
        try {
            var idField = User.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(user, id);
            return user;
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new RuntimeException("Failed to set ID on User", e);
        }
    }
}
