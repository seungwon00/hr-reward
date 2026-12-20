package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V21 (학년 확장·생년월일·소속 반): 유치부 학년 허용, 열린 소속 반끼리 이름 중복 금지(닫은 반 이름은 재사용), 소속 반 FK
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V21MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v21@test.com', '원장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        storeId = lastId();
    }

    @Test
    void kindergartenGradesAreAllowedAndUnknownGradesRejected() {
        for (String grade : new String[]{"KINDER_5", "KINDER_6", "KINDER_7", "E1", "H3", "ETC"}) {
            assertThatCode(() -> insertStudent(grade, null, null)).doesNotThrowAnyException();
        }
        assertThatThrownBy(() -> insertStudent("KINDER_4", null, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertStudent("5", null, null)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void birthDateAndGroupAreOptional() {
        Long groupId = insertGroup("초등부", 1, false);

        Long withBoth = insertStudent("E1", "2019-05-01", groupId);
        Long withNeither = insertStudent("E1", null, null);

        assertThat(jdbcTemplate.queryForObject("SELECT birth_date FROM students WHERE id = ?", String.class, withBoth))
                .isEqualTo("2019-05-01");
        assertThat(jdbcTemplate.queryForObject("SELECT group_id FROM students WHERE id = ?", Long.class, withNeither))
                .isNull();
    }

    @Test
    void openGroupNamesAreUniquePerAcademyButClosedNamesCanBeReused() {
        insertGroup("초등부", 1, false);

        assertThatThrownBy(() -> insertGroup("초등부", 2, false)).isInstanceOf(DataAccessException.class);
        // 닫은 반 이름은 다시 쓸 수 있다
        insertGroup("중등부", 2, true);
        assertThatCode(() -> insertGroup("중등부", 3, false)).doesNotThrowAnyException();
    }

    @Test
    void studentsMustPointToAnExistingGroup() {
        assertThatThrownBy(() -> insertStudent("E1", null, 999_999L)).isInstanceOf(DataAccessException.class);
    }

    private Long insertGroup(String name, int sortOrder, boolean closed) {
        jdbcTemplate.update("""
                INSERT INTO student_groups (store_id, name, sort_order, closed_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, NOW(6), NOW(6))
                """, storeId, name, sortOrder, closed ? java.sql.Timestamp.valueOf("2027-03-01 10:00:00") : null);
        return lastId();
    }

    private Long insertStudent(String grade, String birthDate, Long groupId) {
        jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, birth_date, group_id, status, created_by,
                                      created_at, updated_at)
                VALUES (?, '김민준', ?, ?, ?, 'PENDING_CONSENT', ?, NOW(6), NOW(6))
                """, storeId, grade, birthDate, groupId, userId);
        return lastId();
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
