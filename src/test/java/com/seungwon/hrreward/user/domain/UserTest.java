package com.seungwon.hrreward.user.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    private final User user = User.create("user@test.com", "hash", "홍길동", "010-0000-0000");

    @Test
    void createdUserIsActive() {
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void createdUserIsNotEmailVerified() {
        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getEmailVerifiedAt()).isNull();
    }

    @Test
    void verifyEmailRecordsTimeOnlyOnce() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 20, 10, 0);

        user.verifyEmail(now);

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getEmailVerifiedAt()).isEqualTo(now);
        assertThatThrownBy(() -> user.verifyEmail(now.plusDays(1)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_ALREADY_VERIFIED);
        assertThat(user.getEmailVerifiedAt()).isEqualTo(now);
    }

    @Test
    void createdUserIsAStandardAccount() {
        assertThat(user.getAccountType()).isEqualTo(AccountType.STANDARD);
        assertThat(user.isChild()).isFalse();
        assertThat(user.getChildOrigin()).isNull();
        assertThat(user.getLoginId()).isNull();
    }

    @Test
    void childAccountHasLowercaseLoginIdAndNoEmailOrPhone() {
        User child = User.createChild("Kid01", "hash", "김민준", ChildOrigin.GUARDIAN);

        assertThat(child.isChild()).isTrue();
        assertThat(child.getAccountType()).isEqualTo(AccountType.CHILD);
        assertThat(child.getChildOrigin()).isEqualTo(ChildOrigin.GUARDIAN);
        assertThat(child.getLoginId()).isEqualTo("kid01");
        assertThat(child.getEmail()).isNull();
        assertThat(child.getPhone()).isNull();
        assertThat(child.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void childAccountCannotBeEmailVerified() {
        User child = User.createChild("kid01", "hash", "김민준", ChildOrigin.SELF);

        assertThatThrownBy(() -> child.verifyEmail(LocalDateTime.of(2026, 12, 20, 10, 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CHILD_ACCOUNT_RESTRICTED);
        assertThat(child.isEmailVerified()).isFalse();
    }

    @Test
    void studentAccountIsSuspendedAndResumed() {
        User child = User.createChild("kid01", "hash", "김민준", ChildOrigin.GUARDIAN);

        child.suspend();
        child.suspend();
        assertThat(child.getStatus()).isEqualTo(UserStatus.SUSPENDED);

        child.resume();
        child.resume();
        assertThat(child.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void anonymizedStudentAccountFreesItsLoginIdAndForgetsTheName() {
        User child = User.createChild("kid01", "hash", "김민준", ChildOrigin.SELF);

        child.anonymizeStudentAccount();

        assertThat(child.getLoginId()).isNull();
        assertThat(child.getName()).isEqualTo(User.ANONYMIZED_STUDENT_NAME);
        assertThat(child.getPassword()).isNull();
        assertThat(child.getStatus()).isEqualTo(UserStatus.WITHDRAWN);
        assertThat(child.getChildOrigin()).isEqualTo(ChildOrigin.SELF);
    }

    @Test
    void studentAccountOperationsRefuseAStandardAccount() {
        assertThatThrownBy(user::suspend).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(user::resume).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(user::anonymizeStudentAccount).isInstanceOf(IllegalStateException.class);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void sessionGenerationStartsAtZeroAndAdvancesPastCachedValue() {
        assertThat(user.getSessionGeneration()).isZero();

        assertThat(user.advanceSessionGeneration(0)).isEqualTo(1);
        assertThat(user.advanceSessionGeneration(0)).isEqualTo(2);
        // 캐시가 DB보다 앞서 있으면 그보다 1 크게
        assertThat(user.advanceSessionGeneration(7)).isEqualTo(8);
        assertThat(user.getSessionGeneration()).isEqualTo(8);
    }

    @Test
    void withdrawChangesStatus() {
        user.withdraw();

        assertThat(user.getStatus()).isEqualTo(UserStatus.WITHDRAWN);
    }

    @Test
    void withdrawnUserCannotWithdrawAgain() {
        user.withdraw();

        assertThatThrownBy(user::withdraw)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USER_ALREADY_WITHDRAWN);
    }
}
