package com.waregang.receiving_service.security.domain;

import com.waregang.receiving_service.security.Authority;
import com.waregang.receiving_service.security.internal.domain.Credentials;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CredentialsTest {

    private static final String EMAIL = "worker@warehouse.com";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedPasswordHash";
    private static final String WAREHOUSE_ID = "WH-001";

    @Test
    void register_validParams_createsCredentialsWithGeneratedIdAndFields() {
        Credentials credentials = Credentials.register(
                EMAIL,
                ENCODED_PASSWORD,
                WAREHOUSE_ID,
                List.of(Authority.WORKER, Authority.MANAGER)
        );

        assertThat(credentials)
                .satisfies(c -> assertThat(c.getId()).isNotNull())
                .returns(EMAIL, Credentials::getEmail)
                .returns(EMAIL, Credentials::getUsername)
                .returns(ENCODED_PASSWORD, Credentials::getPassword)
                .returns(WAREHOUSE_ID, Credentials::getWarehouseId)
                .satisfies(c -> assertThat(c.getAuthorities()).containsExactlyInAnyOrder(
                        new SimpleGrantedAuthority("WORKER"),
                        new SimpleGrantedAuthority("MANAGER")
                ));
    }

    @Test
    void equalsAndHashCode_sameId_returnsTrueAndMatchingHashCode() {
        Credentials first = Credentials.register(EMAIL, ENCODED_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));
        Credentials second = Credentials.register("other@warehouse.com", ENCODED_PASSWORD, WAREHOUSE_ID, List.of(Authority.ADMIN));
        UUID sharedId = UUID.randomUUID();
        ReflectionTestUtils.setField(first, "id", sharedId);
        ReflectionTestUtils.setField(second, "id", sharedId);

        assertThat(first)
                .isEqualTo(first)
                .isEqualTo(second)
                .hasSameHashCodeAs(second);
    }

    @Test
    void equals_differentIdOrNonCredentialsObject_returnsFalse() {
        Credentials first = Credentials.register(EMAIL, ENCODED_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));
        Credentials second = Credentials.register(EMAIL, ENCODED_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));

        assertThat(first)
                .isNotEqualTo(second)
                .isNotEqualTo("not-credentials")
                .isNotEqualTo(null);
    }
}
