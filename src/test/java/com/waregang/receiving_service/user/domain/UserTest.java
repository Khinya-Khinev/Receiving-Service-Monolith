package com.waregang.receiving_service.user.domain;

import com.waregang.receiving_service.test_utils.builders.UserBuilder;
import com.waregang.receiving_service.user.internal.domain.User;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    private static final String NICKNAME = "JohnDoe";
    private static final String EMAIL = "john@warehouse.com";

    @Test
    void create_validParams_setsGeneratedIdNicknameAndEmail() {
        User user = User.create(NICKNAME, EMAIL);

        assertThat(user)
                .satisfies(u -> assertThat(u.getId()).isNotNull())
                .returns(NICKNAME, User::getNickname)
                .returns(EMAIL, User::getEmail);
    }

    @Test
    void equalsAndHashCode_sameId_returnsTrueAndMatchingHashCode() {
        UUID sharedId = UUID.randomUUID();
        User first = UserBuilder.aUser().withNickname("First").withEmail("first@warehouse.com").buildWithId(sharedId);
        User second = UserBuilder.aUser().withNickname("Second").withEmail("second@warehouse.com").buildWithId(sharedId);

        assertThat(first)
                .isEqualTo(first)
                .isEqualTo(second)
                .hasSameHashCodeAs(second);
    }

    @Test
    void equals_differentIdOrNonUserObject_returnsFalse() {
        User first = User.create(NICKNAME, EMAIL);
        User second = User.create(NICKNAME, EMAIL);

        assertThat(first)
                .isNotEqualTo(second)
                .isNotEqualTo("not-a-user")
                .isNotEqualTo(null);
    }
}
