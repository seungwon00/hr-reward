package com.seungwon.hrreward.guardian.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학부모 앱 동의·철회 (설계 8.2·8.4, PR 6a-1 결정 3): 앱 동의는 지금 문안 버전으로만(N003)·한 번(N001).
// 앱 철회 = 즉시 사용 중지(PIN·적립·상세 조회) + 생년월일 비움 + 미사용 코드 폐기, 파기는 철회일 + 3일.
// 그 사이 원장이 서면 동의를 다시 기록하면 되살아난다. 원장 화면에 누가·언제·파기 예정일, 다른 보호자 피드에 철회
class GuardianConsentTest extends GuardianApiTestSupport {

    private static final String VERSION = "2026-12-v3";

    @Test
    void appConsentUsesTheCurrentFormOnlyOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long guardian = linkedGuardian(storeId, owner, studentId);

        getAs(guardian, childUrl(studentId) + "/consent-form")
                .andExpect(jsonPath("$.academyName").value("한빛학원"))
                .andExpect(jsonPath("$.studentName").value("김민준"))
                .andExpect(jsonPath("$.consentVersion").value(VERSION))
                .andExpect(jsonPath("$.retentionDaysAfterLeave").value(365))
                .andExpect(jsonPath("$.graceDays").value(3))
                .andExpect(jsonPath("$.myConsent").value(nullValue()));

        grant(guardian, studentId, "2026-12-v2")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("N003"));
        grant(guardian, studentId, VERSION)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myConsent.consentVersion").value(VERSION))
                .andExpect(jsonPath("$.myConsent.agreedAt").value(TODAY + "T10:00:00"))
                .andExpect(jsonPath("$.myConsent.upToDate").value(true));
        grant(guardian, studentId, VERSION)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("N001"));

        String name = jdbcTemplate.queryForObject("SELECT name FROM users WHERE id = ?", String.class, guardian);
        getAs(owner, studentsUrl(storeId) + "/" + studentId)
                .andExpect(jsonPath("$.consents", hasSize(2)))
                .andExpect(jsonPath("$.consents[1].kind").value("GRANT"))
                .andExpect(jsonPath("$.consents[1].method").value("APP"))
                .andExpect(jsonPath("$.consents[1].guardianName").value(name));
    }

    @Test
    void aChildWhoLeftCannotBeConsentedAgain() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long guardian = linkedGuardian(storeId, owner, studentId);
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave").andExpect(status().isOk());

        grant(guardian, studentId, VERSION).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E003"));
    }

    @Test
    void appWithdrawalStopsUseAtOnceAndShowsWhoToTheAcademy() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        Pupil minjun = registerPupil(storeId, owner, "김민준", classId);
        patchAs(owner, studentsUrl(storeId) + "/" + minjun.studentId(),
                "{\"name\":\"김민준\",\"grade\":\"E3\",\"birthDate\":\"2018-05-10\"}").andExpect(status().isOk());
        String tablet = pairedDevice(storeId, owner);
        Long mother = linkedGuardian(storeId, owner, minjun.studentId());
        Long father = linkedGuardian(storeId, owner, minjun.studentId());
        String unused = issueLinkCode(storeId, owner, minjun.studentId());
        now(TODAY + "T11:00:00");

        postAs(mother, childUrl(minjun.studentId()) + "/consents/withdraw")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSENT_WITHDRAWN"))
                .andExpect(jsonPath("$.purgeAfter").value("2027-03-05"));

        // 즉시 사용 중지: PIN, 생년월일, 수강, 미사용 코드
        lookup(tablet, minjun.pin()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("D005"));
        assertThat(jdbcTemplate.queryForMap("SELECT pin_hmac, birth_date FROM students WHERE id = ?",
                minjun.studentId()).values()).containsOnlyNulls();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM class_enrollments WHERE student_id = ? AND end_date IS NULL", Integer.class,
                minjun.studentId())).isZero();
        linkWith(createUser(), unused).andExpect(jsonPath("$.code").value("G001"));
        // 철회한 보호자도 다른 보호자도 상세는 404, 목록에는 상태·파기 예정일
        for (Long guardian : new Long[]{mother, father}) {
            getAs(guardian, childUrl(minjun.studentId()) + "/points").andExpect(status().isNotFound());
            getAs(guardian, GUARDIAN + "/children")
                    .andExpect(jsonPath("$[0].status").value("CONSENT_WITHDRAWN"))
                    .andExpect(jsonPath("$[0].purgeAfter").value("2027-03-05"));
        }

        // 원장 화면: 누가·언제·파기 예정일
        String motherName = jdbcTemplate.queryForObject("SELECT name FROM users WHERE id = ?", String.class, mother);
        getAs(owner, studentsUrl(storeId) + "/" + minjun.studentId())
                .andExpect(jsonPath("$.student.status").value("CONSENT_WITHDRAWN"))
                .andExpect(jsonPath("$.student.purgeAfter").value("2027-03-05"))
                .andExpect(jsonPath("$.consents[1].kind").value("WITHDRAW"))
                .andExpect(jsonPath("$.consents[1].method").value("APP"))
                .andExpect(jsonPath("$.consents[1].guardianName").value(motherName))
                .andExpect(jsonPath("$.consents[1].occurredAt").value(TODAY + "T11:00:00"));
    }

    @Test
    void withdrawalNoticeGoesOnlyToOtherGuardians() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long mother = linkedGuardian(storeId, owner, studentId);
        Long father = linkedGuardian(storeId, owner, studentId);
        now(TODAY + "T11:00:00");

        postAs(mother, childUrl(studentId) + "/consents/withdraw").andExpect(status().isOk());

        // 같은 자녀의 다른 보호자: 피드에 철회 알림, 안 읽음 1
        getAs(father, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items[0].type").value("CONSENT_WITHDRAWN"))
                .andExpect(jsonPath("$.items[0].consentMethod").value("APP"))
                .andExpect(jsonPath("$.items[0].occurredAt").value(TODAY + "T11:00:00"))
                .andExpect(jsonPath("$.items[0].unread").value(true))
                .andExpect(jsonPath("$.unreadCount").value(1));
        getAs(father, GUARDIAN + "/children").andExpect(jsonPath("$[0].unreadCount").value(1));
        // 철회한 본인: 피드·배지에 없다
        getAs(mother, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items[?(@.type == 'CONSENT_WITHDRAWN')]", hasSize(0)))
                .andExpect(jsonPath("$.unreadCount").value(0));
        getAs(mother, GUARDIAN + "/children").andExpect(jsonPath("$[0].unreadCount").value(0));
    }

    @Test
    void anAppConsentToAnOlderFormStaysButCanBeGivenAgain() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long guardian = linkedGuardian(storeId, owner, studentId);
        grant(guardian, studentId, VERSION).andExpect(status().isOk());
        // v3 전에 v2 문안으로 한 앱 동의
        jdbcTemplate.update("UPDATE student_consents SET consent_version = '2026-12-v2' WHERE student_id = ? AND method = 'APP'",
                studentId);

        getAs(guardian, childUrl(studentId) + "/consent-form")
                .andExpect(jsonPath("$.myConsent.consentVersion").value("2026-12-v2"))
                .andExpect(jsonPath("$.myConsent.upToDate").value(false));
        // 다시 동의는 선택: 학생 이용은 그대로
        getAs(guardian, childUrl(studentId) + "/points").andExpect(status().isOk());
        grant(guardian, studentId, VERSION)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myConsent.upToDate").value(true));
    }

    @Test
    void paperConsentWithinTheGracePeriodRestoresTheChild() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long guardian = linkedGuardian(storeId, owner, studentId);
        postAs(guardian, childUrl(studentId) + "/consents/withdraw").andExpect(status().isOk());
        now("2027-03-05T18:00:00"); // 파기 예정일 당일

        String body = postAs(owner, studentsUrl(storeId) + "/" + studentId + "/consents",
                "{\"received\":true,\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.student.status").value("ACTIVE"))
                .andExpect(jsonPath("$.student.purgeAfter").value(nullValue()))
                .andExpect(jsonPath("$.student.pinIssuedAt").value("2027-03-05T18:00:00"))
                .andReturn().getResponse().getContentAsString();

        // 새 PIN은 이 응답에서만, 태블릿에서 바로 쓸 수 있다
        String pin = JsonPath.read(body, "$.pin");
        lookup(pairedDevice(storeId, owner), pin).andExpect(status().isOk());
        getAs(guardian, childUrl(studentId) + "/points").andExpect(status().isOk());
        getAs(owner, studentsUrl(storeId) + "/" + studentId).andExpect(jsonPath("$.pin").value(nullValue()));
    }

    @Test
    void paperConsentAfterTheGracePeriodCannotRestore() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long guardian = linkedGuardian(storeId, owner, studentId);
        postAs(guardian, childUrl(studentId) + "/consents/withdraw").andExpect(status().isOk());
        now("2027-03-06T09:00:00");

        // 파기 예정일(3월 5일)이 지났으면 배치가 아직 돌지 않았어도 이미 파기된 것으로 본다 (원장 화면에서도 404)
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/consents",
                "{\"received\":true,\"guardianName\":\"김보호\"}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
    }

    @Test
    void correctingAVisitOfAWithdrawnChildAwardsNoPoints() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        attendanceRule(storeId, owner, "출석 1번", 1, 10);
        Pupil minjun = registerPupil(storeId, owner, "김민준", classId);
        Pupil seoyeon = registerPupil(storeId, owner, "이서연", classId);
        Long guardian = linkedGuardian(storeId, owner, minjun.studentId());
        now(TODAY + "T18:00:00");
        // 수업이 끝난 뒤 온 기록(결석) → 적립 없음
        Long minjunVisit = addVisit(owner, storeId, minjun.studentId());
        Long seoyeonVisit = addVisit(owner, storeId, seoyeon.studentId());
        assertThat(ledgerSum(minjun.studentId()) + ledgerSum(seoyeon.studentId())).isZero();

        postAs(guardian, childUrl(minjun.studentId()) + "/consents/withdraw").andExpect(status().isOk());
        String inClass = "{\"checkInAt\":\"" + TODAY + "T14:55:00\",\"checkOutAt\":\"" + TODAY + "T16:00:00\"}";
        patchAs(owner, base(storeId) + "/student-visits/" + seoyeonVisit, inClass).andExpect(status().isOk());
        patchAs(owner, base(storeId) + "/student-visits/" + minjunVisit, inClass).andExpect(status().isOk());

        assertThat(balance(seoyeon.studentId())).isEqualTo(10);
        assertThat(ledgerSum(minjun.studentId())).isZero();
        assertThat(balance(minjun.studentId())).isZero();
    }

    @Test
    void closingTheMonthGivesNoPerfectAttendanceToAWithdrawnChild() throws Exception {
        now("2027-03-30T10:00:00");
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClassOn(storeId, owner, "수학", 2);
        Pupil minjun = registerPupil(storeId, owner, "김민준", classId);
        Pupil seoyeon = registerPupil(storeId, owner, "이서연", classId);
        String tablet = pairedDevice(storeId, owner);
        createRule(storeId, owner, "{\"name\":\"개근\",\"metric\":\"PERFECT_MONTH\",\"points\":300}");
        Long guardian = linkedGuardian(storeId, owner, minjun.studentId());
        now("2027-03-30T14:55:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        tap(tablet, seoyeon.pin()).andExpect(status().isOk());
        now("2027-03-30T16:05:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        tap(tablet, seoyeon.pin()).andExpect(status().isOk());
        now("2027-04-01T09:00:00");
        postAs(guardian, childUrl(minjun.studentId()) + "/consents/withdraw").andExpect(status().isOk());

        postAs(owner, base(storeId) + "/student-closings/2027-03").andExpect(status().isCreated());

        assertThat(balance(seoyeon.studentId())).isEqualTo(300);
        assertThat(ledgerSum(minjun.studentId())).isZero();
    }

    private Long addVisit(Long owner, Long storeId, Long studentId) throws Exception {
        String body = postAs(owner, base(storeId) + "/student-visits", """
                {"studentId":%d,"checkInAt":"%sT17:00:00","checkOutAt":"%sT17:30:00"}
                """.formatted(studentId, TODAY, TODAY))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.visitId")).longValue();
    }

    private ResultActions grant(Long guardian, Long studentId, String version) throws Exception {
        return postAs(guardian, childUrl(studentId) + "/consents", "{\"consentVersion\":\"" + version + "\"}");
    }
}
