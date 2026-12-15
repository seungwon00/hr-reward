package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreType;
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
}
