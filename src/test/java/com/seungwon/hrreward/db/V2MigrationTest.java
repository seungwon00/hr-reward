package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V2MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void businessNumberIsNotUnique() {
        insertStore("1234567890");
        insertStore("1234567890");

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM stores WHERE business_number = '1234567890'", Integer.class);
        assertThat(count).isEqualTo(2);
    }

    private void insertStore(String businessNumber) {
        jdbcTemplate.update("""
                INSERT INTO stores (name, business_number, status, created_at, updated_at)
                VALUES ('매장', ?, 'ACTIVE', NOW(6), NOW(6))
                """, businessNumber);
    }
}
