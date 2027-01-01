package com.seungwon.hrreward.studentpurge;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import com.seungwon.hrreward.guardian.repository.GuardianLinkRepository;
import com.seungwon.hrreward.student.repository.ClassEnrollmentRepository;
import com.seungwon.hrreward.student.repository.StudentConsentRepository;
import com.seungwon.hrreward.student.repository.StudentRepository;
import com.seungwon.hrreward.studentattendance.service.StudentVisitService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 파기 배치 (결정 21·23): 파기 예정일이 지난 학생의 10개 표 행과 학생 행을 지우고, 철회였다면 익명 기록만 남긴다.
// 테스트 설정에서 cron은 꺼져 있으므로 StudentPurgeJob.run()을 직접 부른다.
@ExtendWith(OutputCaptureExtension.class)
class StudentPurgeTest extends GuardianApiTestSupport {

    /** students를 FK로 가리키는 표 전부 (파기 순서대로) */
    private static final List<String> STUDENT_TABLES = List.of("coupons", "student_point_ledger",
            "student_closing_summaries", "student_session_marks", "attendance_notices", "student_visits", "class_enrollments",
            "student_link_codes", "guardian_links", "student_consents");

    @Autowired
    private StudentPurgeJob job;

    @Autowired
    private StudentPurgeService purgeService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private StudentConsentRepository consentRepository;

    @Autowired
    private ClassEnrollmentRepository enrollmentRepository;

    @Autowired
    private GuardianLinkRepository linkRepository;

    @Autowired
    private StudentRepository studentRepository;

    @MockitoSpyBean
    private StudentVisitService visitService;

    @Test
    void purgesEveryRowOfTheStudentButKeepsOthersAndAnAnonymousRecord() throws Exception {
        Academy academy = academyWithMarchClosed("김철회", "이수강");
        Academy other = academyWithMarchClosed("박다른");
        Long withdrawn = academy.students().get("김철회");
        Long staying = academy.students().get("이수강");
        Long elsewhere = other.students().get("박다른");
        Map<String, Integer> stayingRows = rows(staying);
        Map<String, Integer> elsewhereRows = rows(elsewhere);
        assertThat(rows(withdrawn).values()).allMatch(n -> n > 0); // 10개 표 모두 행이 있는 상태에서 시작
        now("2027-04-01T10:00:00");
        paperWithdraw(academy, withdrawn); // 서면 철회 → 파기 예정일 = 당일

        now("2027-04-02T03:30:00");
        job.run();

        assertThat(rows(withdrawn).values()).containsOnly(0);
        assertThat(studentExists(withdrawn)).isFalse();
        assertThat(rows(staying)).isEqualTo(stayingRows);
        assertThat(rows(elsewhere)).isEqualTo(elsewhereRows);
        // 익명 기록: 학원·방식·문안 버전·철회 시각·파기 시각만
        assertThat(jdbcTemplate.queryForList("""
                SELECT store_id, method, form_version, withdrawn_at, purged_at FROM consent_withdrawal_records
                WHERE store_id = ?""", academy.storeId()))
                .singleElement()
                .satisfies(r -> {
                    assertThat(r.get("method")).isEqualTo("PAPER");
                    assertThat(r.get("form_version")).isEqualTo("2026-12-v3");
                    assertThat(r.get("withdrawn_at")).isEqualTo(LocalDateTime.parse("2027-04-01T10:00:00"));
                    assertThat(r.get("purged_at")).isEqualTo(LocalDateTime.parse("2027-04-02T03:30:00"));
                });
        assertThat(anonymousRecords(other.storeId())).isZero();
        // 학원 단위 마감 자체는 남는다
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_attendance_closings WHERE store_id = ?",
                Integer.class, academy.storeId())).isEqualTo(1);
    }

    @Test
    void theStudentStaysOnThePurgeDateAndIsGoneTheNextDay() throws Exception {
        Academy academy = academyWithMarchClosed("김철회");
        Long studentId = academy.students().get("김철회");
        now("2027-04-01T10:00:00");
        paperWithdraw(academy, studentId);

        now("2027-04-01T23:59:00"); // 파기 예정일 당일
        job.run();
        assertThat(studentExists(studentId)).isTrue();

        now("2027-04-02T03:30:00");
        job.run();
        assertThat(studentExists(studentId)).isFalse();
    }

    @Test
    void anAppWithdrawalWaitsTheGraceDaysAndARestoredChildIsNotPurged() throws Exception {
        Academy academy = academyWithMarchClosed("김유예", "이복귀");
        Long waiting = academy.students().get("김유예");
        Long restored = academy.students().get("이복귀");
        Long guardian = linkedGuardian(academy.storeId(), academy.owner(), waiting);
        Long otherGuardian = linkedGuardian(academy.storeId(), academy.owner(), restored);
        now("2027-04-01T10:00:00");
        postAs(guardian, childUrl(waiting) + "/consents/withdraw").andExpect(status().isOk());
        postAs(otherGuardian, childUrl(restored) + "/consents/withdraw").andExpect(status().isOk());
        // 유예 중 학원에 서면 동의를 다시 해서 되살아났다
        now("2027-04-03T10:00:00");
        postAs(academy.owner(), studentsUrl(academy.storeId()) + "/" + restored + "/consents",
                "{\"received\":true,\"guardianName\":\"이보호\"}").andExpect(status().isOk());

        now("2027-04-04T03:30:00"); // 철회일 + 3일 = 파기 예정일 당일
        job.run();
        assertThat(studentExists(waiting)).isTrue();

        now("2027-04-05T03:30:00");
        job.run();
        assertThat(studentExists(waiting)).isFalse();
        assertThat(studentExists(restored)).isTrue();
        assertThat(rows(restored).get("student_consents")).isEqualTo(3); // 동의 → 앱 철회 → 서면 동의 이력 그대로
        assertThat(jdbcTemplate.queryForList("SELECT method FROM consent_withdrawal_records WHERE store_id = ?",
                String.class, academy.storeId())).containsExactly("APP");
    }

    @Test
    void aLeftStudentIsPurgedAfterRetentionWithoutAnAnonymousRecord() throws Exception {
        Academy academy = academyWithMarchClosed("김퇴원");
        Long studentId = academy.students().get("김퇴원");
        now("2027-04-01T10:00:00");
        postAs(academy.owner(), studentsUrl(academy.storeId()) + "/" + studentId + "/leave").andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT purge_after FROM students WHERE id = ?", String.class,
                studentId)).isEqualTo("2028-03-31"); // 퇴원일 + 365일

        now("2028-03-31T03:30:00");
        job.run();
        assertThat(studentExists(studentId)).isTrue();

        now("2028-04-01T03:30:00");
        job.run();
        assertThat(rows(studentId).values()).containsOnly(0);
        assertThat(studentExists(studentId)).isFalse();
        assertThat(anonymousRecords(academy.storeId())).isZero();
    }

    @Test
    void runningTwiceGivesTheSameResult() throws Exception {
        Academy academy = academyWithMarchClosed("김철회", "이수강");
        Long withdrawn = academy.students().get("김철회");
        now("2027-04-01T10:00:00");
        paperWithdraw(academy, withdrawn);
        now("2027-04-02T03:30:00");
        job.run();
        Map<String, Integer> stayingRows = rows(academy.students().get("이수강"));

        StudentPurgeJob.Result second = job.run();

        assertThat(second.targets()).isZero();
        assertThat(second.purged()).isZero();
        assertThat(rows(withdrawn).values()).containsOnly(0);
        assertThat(rows(academy.students().get("이수강"))).isEqualTo(stayingRows);
        assertThat(anonymousRecords(academy.storeId())).isEqualTo(1);
    }

    @Test
    void aFailingStudentIsRolledBackAndRetriedWhileTheOthersGoOn() throws Exception {
        Academy academy = academyWithMarchClosed("김실패", "이성공");
        Long failing = academy.students().get("김실패");
        Long succeeding = academy.students().get("이성공");
        now("2027-04-01T10:00:00");
        paperWithdraw(academy, failing);
        paperWithdraw(academy, succeeding);
        Map<String, Integer> before = rows(failing);
        // 5단계(방문 기록)에서 실패: 1~4단계에서 지운 행까지 모두 되돌아가야 한다
        doThrow(new IllegalStateException("boom")).when(visitService).deleteAllOfStudent(eq(failing));

        now("2027-04-02T03:30:00");
        StudentPurgeJob.Result first = job.run();

        assertThat(first.failed()).isEqualTo(1);
        assertThat(rows(failing)).isEqualTo(before);
        assertThat(studentExists(failing)).isTrue();
        assertThat(anonymousRecords(academy.storeId())).isEqualTo(1);
        assertThat(studentExists(succeeding)).isFalse();

        // 다음 날 다시 대상이 되어 처리된다
        reset(visitService);
        now("2027-04-03T03:30:00");
        StudentPurgeJob.Result next = job.run();

        assertThat(next.failed()).isZero();
        assertThat(rows(failing).values()).containsOnly(0);
        assertThat(studentExists(failing)).isFalse();
        assertThat(anonymousRecords(academy.storeId())).isEqualTo(2);
    }

    @Test
    void associationsAlreadyLoadedInTheTransactionDoNotComeBack() throws Exception {
        Academy academy = academyWithMarchClosed("김미리");
        Long studentId = academy.students().get("김미리");
        now("2027-04-01T10:00:00");
        paperWithdraw(academy, studentId);
        now("2027-04-02T03:30:00");

        Boolean purged = transactionTemplate.execute(tx -> {
            // 같은 영속성 컨텍스트에 학생과 연관(동의·수강·보호자 연결)을 먼저 불러 둔다
            studentRepository.findById(studentId).orElseThrow().getStore().getName();
            assertThat(consentRepository.findByStudentIdOrderByOccurredAtAscIdAsc(studentId)).isNotEmpty();
            assertThat(enrollmentRepository.findByStudentBetween(studentId, LocalDate.parse("2027-03-01"),
                    LocalDate.parse("2027-04-30"))).isNotEmpty();
            linkRepository.findActiveByStudent(studentId);
            return purgeService.purge(studentId, LocalDate.parse("2027-04-02"));
        });

        assertThat(purged).isTrue();
        assertThat(rows(studentId).values()).containsOnly(0);
        assertThat(studentExists(studentId)).isFalse();
    }

    @Test
    void theLogHasCountsButNoStudentNames(CapturedOutput output) throws Exception {
        Academy academy = academyWithMarchClosed("김비밀", "이실패");
        Long purged = academy.students().get("김비밀");
        Long failing = academy.students().get("이실패");
        now("2027-04-01T10:00:00");
        paperWithdraw(academy, purged);
        paperWithdraw(academy, failing);
        doThrow(new IllegalStateException("이실패 학생 " + failing)).when(visitService).deleteAllOfStudent(eq(failing));

        now("2027-04-02T03:30:00");
        int start = output.getAll().length();
        job.run();
        // 배치가 도는 동안 찍힌 것만 본다 (테스트 준비 중의 SQL 로그는 빼고)
        String log = output.getAll().substring(start);

        assertThat(log).contains("student purge: targets=2 purged=1 skipped=0 failed=1")
                .contains("student purge: store=" + academy.storeId() + " purged=1 failed=1")
                .contains("student purge failed: store=" + academy.storeId() + " error=IllegalStateException")
                .doesNotContain("김비밀").doesNotContain("이실패");
    }

    // 한 학원에 3월 한 달 기록이 모두 있는 학생들: 동의·수강·방문·회차 표시·보호자 출석 연락·포인트·쿠폰·연결 코드·보호자 연결,
    // 4월 1일에 3월 마감(마감 결과 줄). 시계는 2027-04-01 10:00
    private Academy academyWithMarchClosed(String... names) throws Exception {
        now(TODAY + "T10:00:00"); // 수업 시간표가 오늘부터 시작하도록 (두 번째 학원을 만들 때도)
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        Long itemId = exchangeItem(storeId, owner, "아이스크림", 50);
        Long scheduleId = jdbcTemplate.queryForObject("SELECT id FROM class_schedules WHERE class_id = ? AND day_of_week = 3",
                Long.class, classId);
        Map<String, Long> students = new LinkedHashMap<>();
        for (String name : names) {
            now(TODAY + "T10:00:00");
            Long studentId = registerPupil(storeId, owner, name, classId).studentId();
            postAs(owner, base(storeId) + "/students/" + studentId + "/points/adjust",
                    "{\"amount\":100,\"memo\":\"칭찬\"}").andExpect(status().isOk());
            postAs(owner, base(storeId) + "/students/" + studentId + "/exchanges", "{\"itemId\":" + itemId + "}")
                    .andExpect(status().isCreated());
            Long guardian = linkedGuardian(storeId, owner, studentId);
            postAs(guardian, childUrl(studentId) + "/attendance-notices", """
                    {"type":"ABSENT","date":"%s"}
                    """.formatted(TODAY)).andExpect(status().isCreated());
            issueLinkCode(storeId, owner, studentId);
            now("2027-03-31T18:00:00");
            postAs(owner, base(storeId) + "/student-visits", """
                    {"studentId":%d,"checkInAt":"%sT15:00:00","checkOutAt":"%sT16:00:00"}
                    """.formatted(studentId, TODAY, TODAY)).andExpect(status().isCreated());
            putAs(owner, base(storeId) + "/student-session-marks", """
                    {"studentId":%d,"scheduleId":%d,"date":"2027-03-03","type":"EXCUSED"}
                    """.formatted(studentId, scheduleId)).andExpect(status().isOk());
            students.put(name, studentId);
        }
        now("2027-04-01T10:00:00");
        postAs(owner, base(storeId) + "/student-closings/2027-03").andExpect(status().isCreated());
        return new Academy(owner, storeId, students);
    }

    @Test
    void studentAccountsAreAnonymizedAndTheirRecordsRemoved() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long younger = registerStudentId(storeId, owner, "김어린");
        Long older = registerStudentId(storeId, owner, "이청소");
        Long staying = registerStudentId(storeId, owner, "박남음");
        jdbcTemplate.update("UPDATE students SET birth_date = '2012-01-01' WHERE id = ?", older);
        Long guardian = linkedGuardian(storeId, owner, younger);
        postAs(guardian, childUrl(younger) + "/account",
                "{\"loginId\":\"younger01\",\"password\":\"password123!\",\"consentVersion\":\"SA-G-1\"}")
                .andExpect(status().isCreated());
        String code = JsonPath.read(postAs(owner, studentsUrl(storeId) + "/" + older + "/account-codes",
                "{\"ageConfirmed\":true}").andReturn().getResponse().getContentAsString(), "$.code");
        mockMvc.perform(post("/api/v1/student-accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(("{\"code\":\"%s\",\"loginId\":\"older001\",\"password\":\"password123!\","
                        + "\"selfAgeConfirmed\":true,\"consentVersion\":\"SA-S-1\"}").formatted(code)))
                .andExpect(status().isCreated());
        postAs(owner, studentsUrl(storeId) + "/" + staying + "/account-codes", "{\"ageConfirmed\":true}")
                .andExpect(status().isCreated());
        Long youngerAccount = accountOf(younger);
        Long olderAccount = accountOf(older);
        now("2027-04-01T10:00:00");
        for (Long studentId : List.of(younger, older)) {
            postAs(owner, studentsUrl(storeId) + "/" + studentId + "/consents/withdraw",
                    "{\"guardianName\":\"김보호\",\"evidenceNote\":\"철회서\"}").andExpect(status().isOk());
        }

        now("2027-04-02T03:30:00");
        job.run();

        assertThat(studentExists(younger)).isFalse();
        assertThat(studentExists(older)).isFalse();
        for (Long account : List.of(youngerAccount, olderAccount)) {
            assertThat(jdbcTemplate.queryForMap("SELECT login_id, name, password, status FROM users WHERE id = ?",
                    account))
                    .containsEntry("login_id", null)
                    .containsEntry("name", "탈퇴한 학생")
                    .containsEntry("password", null)
                    .containsEntry("status", "WITHDRAWN");
        }
        for (String table : List.of("student_account_link_codes", "child_account_guardians", "student_consents")) {
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + table + " WHERE student_id IN (?, ?)", Integer.class, younger, older))
                    .as(table).isZero();
        }
        // 파기 대상이 아닌 학생의 코드, 보호자·원장 계정은 그대로
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_account_link_codes WHERE student_id = ?",
                Integer.class, staying)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, guardian))
                .isEqualTo("ACTIVE");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, owner))
                .isEqualTo("ACTIVE");
    }

    private Long accountOf(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT user_id FROM students WHERE id = ?", Long.class, studentId);
    }

    private void paperWithdraw(Academy academy, Long studentId) throws Exception {
        postAs(academy.owner(), studentsUrl(academy.storeId()) + "/" + studentId + "/consents/withdraw",
                "{\"guardianName\":\"김보호\",\"evidenceNote\":\"철회서\"}").andExpect(status().isOk());
    }

    private Map<String, Integer> rows(Long studentId) {
        Map<String, Integer> rows = new LinkedHashMap<>();
        for (String table : STUDENT_TABLES) {
            rows.put(table, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE student_id = ?",
                    Integer.class, studentId));
        }
        return rows;
    }

    private boolean studentExists(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM students WHERE id = ?", Integer.class, studentId) > 0;
    }

    private Integer anonymousRecords(Long storeId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM consent_withdrawal_records WHERE store_id = ?",
                Integer.class, storeId);
    }

    private record Academy(Long owner, Long storeId, Map<String, Long> students) {
    }
}
