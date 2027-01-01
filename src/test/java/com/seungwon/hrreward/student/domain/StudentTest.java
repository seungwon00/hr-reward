package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreType;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentTest {

    private static final LocalDateTime NOW = LocalDateTime.parse("2027-03-02T10:00:00");
    private final Store academy = Store.create("한빛학원", StoreType.ACADEMY, null, null, null);
    private final IssuedPin pin = new IssuedPin("5821", "a".repeat(64), 1);

    private Student student() {
        return Student.registerWithConsent(academy, " 김민수 ", Grade.E3, null, pin, NOW);
    }

    @Test
    void registeringWithConsentMakesTheStudentActiveWithAPin() {
        Student student = student();

        assertThat(student.getStatus()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(student.getName()).isEqualTo("김민수");
        assertThat(student.getPinHmac()).isEqualTo(pin.hmac());
        assertThat(student.getPinIssuedAt()).isEqualTo(NOW);
        assertThat(student.getPurgeAfter()).isNull();
    }

    @Test
    void studentHasAtMostOneAccount() {
        Student student = student();
        User first = User.createChild("kid0001", "hash", "김민수", ChildOrigin.GUARDIAN);

        student.linkAccount(first);

        assertThat(student.hasAccount()).isTrue();
        assertThatThrownBy(() -> student.linkAccount(User.createChild("kid0002", "hash", "김민수", ChildOrigin.SELF)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_ACCOUNT_EXISTS);
        assertThat(student.getUser()).isSameAs(first);

        student.unlinkAccount();
        assertThat(student.hasAccount()).isFalse();
    }

    @Test
    void selfAccountConsentIsNotAnAcademyConsent() {
        Student student = student();
        User self = User.createChild("kid0001", "hash", "김민수", ChildOrigin.SELF);
        User manager = User.create("owner@test.com", "hash", "원장", "01012345678");

        StudentConsent consent = StudentConsent.appSelf(student, self, "SA-S-1", manager, NOW);

        assertThat(consent.getKind()).isEqualTo(ConsentKind.GRANT);
        assertThat(consent.getMethod()).isEqualTo(ConsentMethod.APP_SELF);
        assertThat(consent.getConsentVersion()).isEqualTo("SA-S-1");
        assertThat(consent.getSelfUser()).isSameAs(self);
        assertThat(consent.getAgeConfirmedBy()).isSameAs(manager);
        assertThat(consent.getSelfAgeConfirmedAt()).isEqualTo(NOW);
        assertThat(consent.getGuardianUser()).isNull();
        assertThat(consent.isAcademyConsent()).isFalse();
        assertThat(StudentConsent.paperGrant(student, "김보호", manager, null, NOW).isAcademyConsent()).isTrue();
        assertThat(StudentConsent.appGrant(student, manager, NOW).isAcademyConsent()).isTrue();
    }

    @Test
    void reissueReplacesThePin() {
        Student student = student();

        student.reissuePin(new IssuedPin("3907", "b".repeat(64), 1), NOW.plusDays(1));

        assertThat(student.getPinHmac()).isEqualTo("b".repeat(64));
        assertThat(student.getPinIssuedAt()).isEqualTo(NOW.plusDays(1));
    }

    @Test
    void leavingClearsThePinAndSchedulesPurgeAfterRetention() {
        Student student = student();

        student.leave(NOW, 365);

        assertThat(student.getStatus()).isEqualTo(StudentStatus.LEFT);
        assertThat(student.getPinHmac()).isNull();
        assertThat(student.getPinKeyVersion()).isNull();
        assertThat(student.getLeftAt()).isEqualTo(NOW);
        assertThat(student.getPurgeAfter()).isEqualTo(LocalDate.parse("2028-03-01"));
        assertThatThrownBy(() -> student.reissuePin(pin, NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_NOT_ACTIVE);
    }

    // 학부모·학생 본인 조회 기준: 수강 중, 또는 퇴원 뒤 파기 예정일 당일까지. 동의 철회는 바로 볼 수 없다
    @Test
    void viewableWhileActiveOrLeftWithinRetentionButNotAfterWithdrawal() {
        Student active = student();
        assertThat(active.isViewableOn(TODAY)).isTrue();

        Student left = student();
        left.leave(NOW, 365);
        assertThat(left.isViewableOn(left.getPurgeAfter())).isTrue();
        assertThat(left.isViewableOn(left.getPurgeAfter().plusDays(1))).isFalse();

        Student withdrawn = student();
        withdrawn.withdrawConsent(NOW, 3);
        assertThat(withdrawn.isViewableOn(TODAY)).isFalse();
    }

    @Test
    void withdrawingConsentStopsUseImmediatelyAndPurgesToday() {
        Student student = student();

        student.withdrawConsent(NOW);

        assertThat(student.getStatus()).isEqualTo(StudentStatus.CONSENT_WITHDRAWN);
        assertThat(student.getPinHmac()).isNull();
        assertThat(student.getPurgeAfter()).isEqualTo(NOW.toLocalDate());
        assertThatThrownBy(() -> student.withdrawConsent(NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONSENT_NOT_GRANTED);
        assertThatThrownBy(() -> student.rename("다른 이름", Grade.E4))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_NOT_ACTIVE);
    }

    @Test
    void aStudentWhoLeftCanStillWithdrawConsentAndIsPurgedSooner() {
        Student student = student();
        student.leave(NOW, 365);

        student.withdrawConsent(NOW.plusDays(10));

        assertThat(student.getStatus()).isEqualTo(StudentStatus.CONSENT_WITHDRAWN);
        assertThat(student.getPurgeAfter()).isEqualTo(LocalDate.parse("2027-03-12"));
        assertThat(student.getLeftAt()).isEqualTo(NOW);
    }

    @Test
    void appWithdrawalStopsUseNowButWaitsBeforePurge() {
        Student student = student();
        student.changeDetails(LocalDate.parse("2019-05-10"), null, NOW.toLocalDate());

        student.withdrawConsent(NOW, 3);

        assertThat(student.isConsentWithdrawn()).isTrue();
        assertThat(student.getPinHmac()).isNull();
        assertThat(student.getBirthDate()).isNull();
        assertThat(student.getPurgeAfter()).isEqualTo(LocalDate.parse("2027-03-05"));
    }

    @Test
    void consentRecordedAgainBeforePurgeRestoresTheStudentWithANewPin() {
        Student student = student();
        student.withdrawConsent(NOW, 3);
        IssuedPin newPin = new IssuedPin("5678", "b".repeat(64), 1);

        student.restoreConsent(newPin, LocalDateTime.parse("2027-03-05T18:00")); // 파기 예정일 당일까지

        assertThat(student.getStatus()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(student.getPurgeAfter()).isNull();
        assertThat(student.getPinHmac()).isEqualTo("b".repeat(64));
    }

    @Test
    void cannotRestoreAfterThePurgeDateOrAStudentWhoLeftOrIsActive() {
        Student late = student();
        late.withdrawConsent(NOW, 3);
        IssuedPin newPin = new IssuedPin("5678", "b".repeat(64), 1);
        assertThatThrownBy(() -> late.restoreConsent(newPin, LocalDateTime.parse("2027-03-06T00:00")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_NOT_ACTIVE);

        Student left = student();
        left.leave(NOW, 365);
        left.withdrawConsent(NOW, 3);
        assertThatThrownBy(() -> left.restoreConsent(newPin, NOW)).isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> student().restoreConsent(newPin, NOW)).isInstanceOf(BusinessException.class);
    }

    // ---------------- 생년월일·만 나이 (설계 academy.md 15.2) ----------------

    private static final LocalDate TODAY = NOW.toLocalDate();

    @Test
    void ageCountsFullYearsAndGoesUpOnTheBirthday() {
        Student student = student();
        student.changeDetails(LocalDate.parse("2019-05-10"), null, TODAY);

        assertThat(student.ageOn(LocalDate.parse("2026-05-09"))).isEqualTo(6);
        assertThat(student.ageOn(LocalDate.parse("2026-05-10"))).isEqualTo(7);
        assertThat(student.ageOn(LocalDate.parse("2027-03-02"))).isEqualTo(7);
    }

    @Test
    void under14UntilTheFourteenthBirthday() {
        Student student = student();
        student.changeDetails(LocalDate.parse("2013-03-02"), null, TODAY);

        // 14번째 생일 전날까지 미만, 생일 당일부터 아님
        assertThat(student.isUnder14(LocalDate.parse("2027-03-01"))).isTrue();
        assertThat(student.isUnder14(LocalDate.parse("2027-03-02"))).isFalse();
    }

    @Test
    void withoutABirthDateTheStudentCountsAsUnder14() {
        Student student = student();

        assertThat(student.getBirthDate()).isNull();
        assertThat(student.ageOn(TODAY)).isNull();
        assertThat(student.isUnder14(TODAY)).isTrue();
    }

    @Test
    void birthDateMustBeBeforeToday() {
        Student student = student();

        for (String date : new String[]{"2027-03-02", "2027-03-03"}) {
            assertThatThrownBy(() -> student.changeDetails(LocalDate.parse(date), null, TODAY))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_BIRTH_DATE_INVALID);
        }
        student.changeDetails(LocalDate.parse("2027-03-01"), null, TODAY);
        assertThat(student.getBirthDate()).isEqualTo(LocalDate.parse("2027-03-01"));
    }

    @Test
    void withdrawingConsentErasesTheBirthDateAtOnce() {
        Student student = student();
        student.changeDetails(LocalDate.parse("2019-05-10"), null, TODAY);

        student.withdrawConsent(NOW);

        assertThat(student.getBirthDate()).isNull();
        assertThatThrownBy(() -> student.changeDetails(LocalDate.parse("2019-05-10"), null, TODAY))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_NOT_ACTIVE);
    }

    @Test
    void closedGroupsCannotBeChanged() {
        StudentGroup group = StudentGroup.create(academy, " 초등부 ", 1);
        assertThat(group.getName()).isEqualTo("초등부");

        group.close(NOW);

        assertThat(group.isOpen()).isFalse();
        assertThatThrownBy(() -> group.rename("중등부"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_GROUP_CLOSED);
    }
}
