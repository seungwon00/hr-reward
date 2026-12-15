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

// V18 (학원 학생·반): PIN 유니크·상태 CHECK, 켜진 반 이름 유니크, 진행 중 수강 1개, 휴원 중복, 시간표 CHECK
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V18MigrationTest {

    private static final String HMAC_A = "a".repeat(64);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long otherStoreId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v18@test.com', '원장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        storeId = insertAcademy();
        otherStoreId = insertAcademy();
    }

    @Test
    void pinIsUniqueWithinAnAcademyOnly() {
        insertStudent(storeId, "ACTIVE", HMAC_A);

        assertThatThrownBy(() -> insertStudent(storeId, "ACTIVE", HMAC_A)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertStudent(otherStoreId, "ACTIVE", HMAC_A)).doesNotThrowAnyException();
    }

    @Test
    void onlyActiveStudentsHoldAPin() {
        assertThatThrownBy(() -> insertStudent(storeId, "ACTIVE", null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertStudent(storeId, "PENDING_CONSENT", HMAC_A))
                .isInstanceOf(DataAccessException.class);
        // 비활성 학생 여럿이 PIN 없이 있을 수 있다 (NULL은 유니크 대상 아님)
        assertThatCode(() -> {
            insertStudent(storeId, "PENDING_CONSENT", null);
            insertStudent(storeId, "PENDING_CONSENT", null);
        }).doesNotThrowAnyException();
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, status, created_by, created_at, updated_at)
                VALUES (?, '학생', 'E3', 'LEFT', ?, NOW(6), NOW(6))
                """, storeId, userId)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, status, created_by, created_at, updated_at)
                VALUES (?, '학생', 'X9', 'PENDING_CONSENT', ?, NOW(6), NOW(6))
                """, storeId, userId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void paperConsentNeedsGuardianAndRecorder() {
        Long studentId = insertStudent(storeId, "ACTIVE", HMAC_A);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO student_consents (student_id, kind, method, consent_version, occurred_at, created_at)
                VALUES (?, 'GRANT', 'PAPER', 'v1', NOW(6), NOW(6))
                """, studentId)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update("""
                INSERT INTO student_consents (student_id, kind, method, consent_version, guardian_name, recorded_by,
                                              occurred_at, created_at)
                VALUES (?, 'GRANT', 'PAPER', 'v1', '김보호', ?, NOW(6), NOW(6))
                """, studentId, userId)).doesNotThrowAnyException();
    }

    @Test
    void activeClassNamesAreUniqueButInactiveOnesMayRepeat() {
        insertClass("A반", true);

        assertThatThrownBy(() -> insertClass("A반", true)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> {
            insertClass("A반", false);
            insertClass("A반", false);
        }).doesNotThrowAnyException();
    }

    @Test
    void oneOngoingEnrollmentPerStudentAndClass() {
        Long classId = insertClass("A반", true);
        Long studentId = insertStudent(storeId, "ACTIVE", HMAC_A);
        insertEnrollment(classId, studentId, null);

        assertThatThrownBy(() -> insertEnrollment(classId, studentId, null)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertEnrollment(classId, studentId, "2027-03-31")).doesNotThrowAnyException();
    }

    @Test
    void scheduleTimesAndValidityAreChecked() {
        Long classId = insertClass("A반", true);
        String sql = """
                INSERT INTO class_schedules (class_id, day_of_week, start_time, end_time, valid_from, valid_to, created_at)
                VALUES (?, ?, ?, ?, '2027-03-02', ?, NOW(6))
                """;

        assertThatThrownBy(() -> jdbcTemplate.update(sql, classId, 1, "16:00", "15:00", null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(sql, classId, 8, "15:00", "16:00", null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(sql, classId, 1, "15:00", "16:00", "2027-03-01"))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update(sql, classId, 1, "15:00", "16:00", "2027-03-02"))
                .doesNotThrowAnyException();
    }

    @Test
    void holidayIsUniquePerDayAndTarget() {
        Long classId = insertClass("A반", true);
        String sql = "INSERT INTO academy_holidays (store_id, holiday_date, class_id, created_at) VALUES (?, '2027-03-03', ?, NOW(6))";
        jdbcTemplate.update(sql, storeId, null);

        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, null)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update(sql, storeId, classId)).doesNotThrowAnyException();
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, classId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void settingsHaveDefaultsAndRanges() {
        jdbcTemplate.update("INSERT INTO academy_settings (store_id, created_at, updated_at) VALUES (?, NOW(6), NOW(6))",
                storeId);

        assertThat(jdbcTemplate.queryForMap("SELECT * FROM academy_settings WHERE store_id = ?", storeId))
                .containsEntry("pin_length", 4)
                .containsEntry("retention_days_after_leave", 365)
                .containsEntry("student_late_grace_minutes", 5);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE academy_settings SET pin_length = 5 WHERE store_id = ?", storeId))
                .isInstanceOf(DataAccessException.class);
    }

    private Long insertAcademy() {
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        return lastId();
    }

    private Long insertStudent(Long store, String status, String hmac) {
        jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, status, pin_hmac, pin_key_version, pin_issued_at,
                                      created_by, created_at, updated_at)
                VALUES (?, '학생', 'E3', ?, ?, ?, ?, ?, NOW(6), NOW(6))
                """, store, status, hmac, hmac == null ? null : 1, hmac == null ? null : "2027-03-02 10:00:00", userId);
        return lastId();
    }

    private Long insertClass(String name, boolean active) {
        jdbcTemplate.update("INSERT INTO classes (store_id, name, active, created_at, updated_at) VALUES (?, ?, ?, NOW(6), NOW(6))",
                storeId, name, active);
        return lastId();
    }

    private void insertEnrollment(Long classId, Long studentId, String endDate) {
        jdbcTemplate.update("""
                INSERT INTO class_enrollments (class_id, student_id, start_date, end_date, created_at, updated_at)
                VALUES (?, ?, '2027-03-02', ?, NOW(6), NOW(6))
                """, classId, studentId, endDate);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
