package com.waregang.receivingservice.idempotency.internal.infrastructure;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

@Repository
@RequiredArgsConstructor
public class IdempotencyKeysRepository {

    private static final String CLAIM_SQL = """
            INSERT INTO idempotency_keys (user_id, idem_key)
            VALUES (?, ?)
            ON CONFLICT (user_id, idem_key) DO NOTHING
            """;

    private static final String DELETE_EXPIRED_SQL = """
            DELETE FROM idempotency_keys
            WHERE created_at < now() - (? * interval '1 second')
            """;

    private final JdbcTemplate jdbcTemplate;

    /**
     * Atomically claims {@code (userId, key)} inside the current transaction using
     * {@code INSERT ... ON CONFLICT (user_id, idem_key) DO NOTHING}.
     *
     * <p>Returns {@code false} only when PostgreSQL reports a conflict on the primary key
     * (0 inserted rows). Database connectivity, timeout, or SQL failures propagate as
     * {@link org.springframework.dao.DataAccessException} and are never masked as duplicates.
     *
     * @return {@code true} if claimed, {@code false} if the key already exists
     */
    public boolean claim(String userId, String key) {
        int rows = jdbcTemplate.update(CLAIM_SQL, userId, key);
        return rows == 1;
    }

    /**
     * Removes idempotency keys older than {@code ttl}.
     *
     * @return number of deleted rows
     */
    public int deleteOlderThan(Duration ttl) {
        return jdbcTemplate.update(DELETE_EXPIRED_SQL, ttl.toSeconds());
    }
}
