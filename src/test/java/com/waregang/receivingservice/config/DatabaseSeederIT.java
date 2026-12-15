package com.waregang.receivingservice.config;

import com.waregang.receivingservice.seed.DatabaseSeeder;
import com.waregang.receivingservice.seed.DevSeedProperties;
import com.waregang.receivingservice.testutils.BaseIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseSeederIT extends BaseIT {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsAllTablesIdempotentlyViaPostgresCopy() throws Exception {
        DevSeedProperties props = new DevSeedProperties();
        props.setAsns(4);
        props.setUnitsPerAsn(50);
        props.setContentsPerAsn(200);
        props.setReceipts(1);
        props.setUsers(5);
        props.setSkus(50);

        DatabaseSeeder seeder = new DatabaseSeeder(dataSource, jdbcTemplate, passwordEncoder, props);
        seeder.run();

        assertThat(count("users")).isEqualTo(5);
        assertThat(count("credentials")).isEqualTo(5);
        assertThat(count("user_authorities")).isGreaterThanOrEqualTo(5);
        assertThat(count("asn")).isEqualTo(4);
        assertThat(count("handling_units")).isEqualTo(200);
        assertThat(count("contents")).isEqualTo(800);
        assertThat(count("goods_receipts")).isEqualTo(1);
        assertThat(count("worker_receiving_sessions")).isGreaterThanOrEqualTo(1);
        assertThat(count("received_handling_units")).isGreaterThan(0);
        assertThat(count("received_contents")).isGreaterThan(0);

        String hash = jdbcTemplate.queryForObject(
                "SELECT password FROM credentials WHERE email = 'admin01@waregang.local'",
                String.class
        );
        assertThat(passwordEncoder.matches("string", hash)).isTrue();

        // Second run without reset must be idempotent (no duplicates, no constraint errors)
        seeder.run();
        assertThat(count("asn")).isEqualTo(4);
        assertThat(count("handling_units")).isEqualTo(200);

        // Reset mode truncates and re-seeds cleanly across multiple COPY flush chunks (> 4M chars)
        props.setReset(true);
        props.setAsns(8);
        props.setUnitsPerAsn(500);
        props.setContentsPerAsn(10000);
        props.setReceipts(2);
        seeder.run();
        assertThat(count("asn")).isEqualTo(8);
        assertThat(count("handling_units")).isEqualTo(4000);
        assertThat(count("contents")).isEqualTo(80000);
        assertThat(count("goods_receipts")).isEqualTo(2);
    }

    private long count(String table) {
        Long value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return value != null ? value : 0L;
    }
}
