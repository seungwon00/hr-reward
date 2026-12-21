package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// V22 (쿠폰 종류·보상 규칙 아이콘): 두 표에 icon_key VARCHAR(30) NULL. 아이콘 없이 넣던 행은 NULL, CHECK 없음(서버 enum이 검증)
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V22MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v22@test.com', '원장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        storeId = lastId();
    }

    @Test
    void iconColumnsAreNullableVarchar30() {
        for (String table : new String[]{"coupon_templates", "student_reward_rules"}) {
            Map<String, Object> column = jdbcTemplate.queryForMap("""
                    SELECT data_type, character_maximum_length, is_nullable
                    FROM information_schema.columns
                    WHERE table_schema = DATABASE() AND table_name = ? AND column_name = 'icon_key'
                    """, table);
            assertThat(column.get("DATA_TYPE")).isEqualTo("varchar");
            assertThat(((Number) column.get("CHARACTER_MAXIMUM_LENGTH")).intValue()).isEqualTo(30);
            assertThat(column.get("IS_NULLABLE")).isEqualTo("YES");
        }
    }

    @Test
    void rowsInsertedWithoutAnIconHaveNull() {
        Long templateId = insertTemplate();
        Long ruleId = insertRule();

        assertThat(jdbcTemplate.queryForObject("SELECT icon_key FROM coupon_templates WHERE id = ?", String.class,
                templateId)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT icon_key FROM student_reward_rules WHERE id = ?", String.class,
                ruleId)).isNull();
    }

    @Test
    void anyKeyIsStoredBecauseTheServerValidatesIt() {
        Long templateId = insertTemplate();
        jdbcTemplate.update("UPDATE coupon_templates SET icon_key = 'NOT_IN_THE_LIST' WHERE id = ?", templateId);

        assertThat(jdbcTemplate.queryForObject("SELECT icon_key FROM coupon_templates WHERE id = ?", String.class,
                templateId)).isEqualTo("NOT_IN_THE_LIST");
    }

    private Long insertTemplate() {
        jdbcTemplate.update("""
                INSERT INTO coupon_templates (store_id, name, valid_days, active, created_by, created_at, updated_at)
                VALUES (?, '간식', 30, TRUE, ?, NOW(6), NOW(6))
                """, storeId, userId);
        return lastId();
    }

    private Long insertRule() {
        jdbcTemplate.update("""
                INSERT INTO student_reward_rules (store_id, name, metric, threshold, period, points, active, created_by,
                                                  created_at, updated_at)
                VALUES (?, '간식', 'ATTENDANCE_DAYS', 10, 'MONTH', 100, TRUE, ?, NOW(6), NOW(6))
                """, storeId, userId);
        return lastId();
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
