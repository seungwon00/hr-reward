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

// V19 (태블릿·학생 방문·회차 처리): 단말 상태 CHECK, 학생당 열린 방문 1개, 방문 CHECK, 회차 처리 유니크·시간표 삭제 시 함께 삭제
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V19MigrationTest {

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long studentId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v19@test.com', '원장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, status, pin_hmac, pin_key_version, pin_issued_at,
                                      created_by, created_at, updated_at)
                VALUES (?, '김민준', 'E3', 'ACTIVE', ?, 1, NOW(6), ?, NOW(6), NOW(6))
                """, storeId, HASH_A, userId);
        studentId = lastId();
    }

    @Test
    void pairingDeviceHasACodeAndNoCredential() {
        assertThatCode(() -> insertDevice("PAIRING", HASH_A, "2027-03-02 10:10:00", null, null, null))
                .doesNotThrowAnyException();
        // 코드 없는 PAIRING, 자격이 있는 PAIRING
        assertThatThrownBy(() -> insertDevice("PAIRING", null, null, null, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertDevice("PAIRING", HASH_B, "2027-03-02 10:10:00", HASH_B, null, null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void pairedDevicesHaveACredentialAndNoCode() {
        assertThatCode(() -> insertDevice("ACTIVE", null, null, HASH_A, null, null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> insertDevice("ACTIVE", null, null, null, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertDevice("ACTIVE", HASH_B, "2027-03-02 10:10:00", HASH_B, null, null))
                .isInstanceOf(DataAccessException.class);
        // 잠김은 잠긴 시각, 사용 중지는 중지 시각이 있어야 한다
        assertThatThrownBy(() -> insertDevice("LOCKED", null, null, HASH_B, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertDevice("REVOKED", null, null, null, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertDevice("REVOKED", null, null, null, null, "2027-03-02 10:00:00"))
                .doesNotThrowAnyException();
    }

    @Test
    void credentialAndPairingCodeAreUnique() {
        insertDevice("ACTIVE", null, null, HASH_A, null, null);
        insertDevice("PAIRING", HASH_B, "2027-03-02 10:10:00", null, null, null);

        assertThatThrownBy(() -> insertDevice("ACTIVE", null, null, HASH_A, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertDevice("PAIRING", HASH_B, "2027-03-02 10:10:00", null, null, null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void aStudentHasAtMostOneOpenVisit() {
        Long deviceId = insertDevice("ACTIVE", null, null, HASH_A, null, null);
        Long first = insertKioskVisit(deviceId, "2027-03-02 15:00:00");

        assertThatThrownBy(() -> insertKioskVisit(deviceId, "2027-03-02 15:05:00"))
                .isInstanceOf(DataAccessException.class);

        // 하원·하원 누락·무효 처리로 닫히면 새로 등원할 수 있다
        jdbcTemplate.update("UPDATE student_visits SET missed_check_out_at = '2027-03-02 23:59:00' WHERE id = ?", first);
        Long second = insertKioskVisit(deviceId, "2027-03-03 15:00:00");
        jdbcTemplate.update("UPDATE student_visits SET voided_at = NOW(6), voided_by = ? WHERE id = ?", userId, second);
        assertThatCode(() -> insertKioskVisit(deviceId, "2027-03-03 15:10:00")).doesNotThrowAnyException();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_visits WHERE open_student_id IS NOT NULL", Integer.class)).isEqualTo(1);
    }

    @Test
    void visitRulesAreChecked() {
        Long deviceId = insertDevice("ACTIVE", null, null, HASH_A, null, null);
        String sql = """
                INSERT INTO student_visits (store_id, student_id, check_in_at, check_out_at, missed_check_out_at,
                    effective_check_in_at, effective_check_out_at, source, presence_method, device_id, created_by,
                    created_at, updated_at)
                VALUES (?, ?, '2027-03-02 15:00:00', ?, ?, '2027-03-02 15:00:00', ?, ?, ?, ?, ?, NOW(6), NOW(6))
                """;
        // 하원이 등원보다 이르다
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, studentId, "2027-03-02 14:00:00", null,
                "2027-03-02 14:00:00", "KIOSK", "KIOSK_PIN", deviceId, null)).isInstanceOf(DataAccessException.class);
        // 하원과 하원 누락이 함께
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, studentId, "2027-03-02 16:00:00",
                "2027-03-02 23:59:00", "2027-03-02 16:00:00", "KIOSK", "KIOSK_PIN", deviceId, null))
                .isInstanceOf(DataAccessException.class);
        // 태블릿 기록인데 태블릿이 없다 / 수동 기록인데 추가한 사람이 없다
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, studentId, "2027-03-02 16:00:00", null,
                "2027-03-02 16:00:00", "KIOSK", "KIOSK_PIN", null, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, studentId, "2027-03-02 16:00:00", null,
                "2027-03-02 16:00:00", "MANUAL", "MANUAL", null, null)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update(sql, storeId, studentId, "2027-03-02 16:00:00", null,
                "2027-03-02 16:00:00", "MANUAL", "MANUAL", null, userId)).doesNotThrowAnyException();
    }

    @Test
    void oneMarkPerSessionAndMarksGoWithTheirTimetableRow() {
        jdbcTemplate.update("INSERT INTO classes (store_id, name, active, created_at, updated_at) VALUES (?, '수학', TRUE, NOW(6), NOW(6))",
                storeId);
        Long classId = lastId();
        jdbcTemplate.update("""
                INSERT INTO class_schedules (class_id, day_of_week, start_time, end_time, valid_from, created_at)
                VALUES (?, 2, '15:00', '16:00', '2027-03-02', NOW(6))
                """, classId);
        Long scheduleId = lastId();
        String sql = """
                INSERT INTO student_session_marks (student_id, class_schedule_id, session_date, type, marked_by,
                                                   created_at, updated_at)
                VALUES (?, ?, '2027-03-02', ?, ?, NOW(6), NOW(6))
                """;
        jdbcTemplate.update(sql, studentId, scheduleId, "EXCUSED", userId);

        assertThatThrownBy(() -> jdbcTemplate.update(sql, studentId, scheduleId, "PRESENT_OVERRIDE", userId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO student_session_marks (student_id, class_schedule_id, session_date, type, marked_by,
                                                   created_at, updated_at)
                VALUES (?, ?, '2027-03-09', 'LATE', ?, NOW(6), NOW(6))
                """, studentId, scheduleId, userId)).isInstanceOf(DataAccessException.class);

        jdbcTemplate.update("DELETE FROM class_schedules WHERE id = ?", scheduleId);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_session_marks", Integer.class)).isZero();
    }

    private Long insertDevice(String status, String codeHash, String codeExpiresAt, String tokenHash, String lockedAt,
                              String revokedAt) {
        jdbcTemplate.update("""
                INSERT INTO kiosk_devices (store_id, name, status, pairing_code_hash, pairing_expires_at, token_hash,
                                           locked_at, revoked_at, created_by, created_at, updated_at)
                VALUES (?, '입구 태블릿', ?, ?, ?, ?, ?, ?, ?, NOW(6), NOW(6))
                """, storeId, status, codeHash, codeExpiresAt, tokenHash, lockedAt, revokedAt, userId);
        return lastId();
    }

    private Long insertKioskVisit(Long deviceId, String at) {
        jdbcTemplate.update("""
                INSERT INTO student_visits (store_id, student_id, check_in_at, effective_check_in_at, source,
                                            presence_method, device_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'KIOSK', 'KIOSK_PIN', ?, NOW(6), NOW(6))
                """, storeId, studentId, at, at, deviceId);
        return lastId();
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
