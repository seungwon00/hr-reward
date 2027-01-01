package com.seungwon.hrreward.studentaccount.domain;

import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreType;
import com.seungwon.hrreward.student.domain.Grade;
import com.seungwon.hrreward.student.domain.IssuedPin;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentAccountLinkCodeTest {

    private static final LocalDateTime NOW = LocalDateTime.parse("2027-03-02T10:00:00");
    private final Student student = Student.registerWithConsent(Store.create("한빛학원", StoreType.ACADEMY, null, null, null),
            "김민준", Grade.M2, null, new IssuedPin("5821", "a".repeat(64), 1), NOW);
    private final User manager = User.create("owner@test.com", "hash", "원장", "01012345678");
    private final User account = User.createChild("minjun01", "hash", "김민준", ChildOrigin.SELF);

    @Test
    void issuedCodeKeepsOnlyTheHashAndTheManagersAgeConfirmation() {
        StudentAccountLinkCode code = StudentAccountLinkCode.issue(student, "ABCDEFGHJK", manager, NOW);

        assertThat(code.getCodeHash()).isEqualTo(SecureTokens.sha256("ABCDEFGHJK"));
        assertThat(code.getCreatedBy()).isSameAs(manager);
        assertThat(code.getAgeConfirmedAt()).isEqualTo(NOW);
        assertThat(code.getExpiresAt()).isEqualTo(NOW.plusDays(7));
        assertThat(code.isUsable(NOW.plusDays(7).minusSeconds(1))).isTrue();
        assertThat(code.isUsable(NOW.plusDays(7))).isFalse();
    }

    @Test
    void codeIsUsedOnce() {
        StudentAccountLinkCode code = StudentAccountLinkCode.issue(student, "ABCDEFGHJK", manager, NOW);

        code.use(account, NOW.plusHours(1));

        assertThat(code.getUsedBy()).isSameAs(account);
        assertThat(code.isOpen()).isFalse();
        assertThatThrownBy(() -> code.use(account, NOW.plusHours(2)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STUDENT_ACCOUNT_CODE_INVALID);
    }

    @Test
    void revokedOrExpiredCodeCannotBeUsed() {
        StudentAccountLinkCode revoked = StudentAccountLinkCode.issue(student, "ABCDEFGHJK", manager, NOW);
        revoked.revoke(NOW.plusHours(1));
        StudentAccountLinkCode expired = StudentAccountLinkCode.issue(student, "BCDEFGHJKM", manager, NOW);

        assertThatThrownBy(() -> revoked.use(account, NOW.plusHours(2))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> expired.use(account, NOW.plusDays(8))).isInstanceOf(BusinessException.class);
        // 만료돼도 폐기 전까지는 학생당 1개 자리를 차지한다
        assertThat(expired.isOpen()).isTrue();
        assertThat(revoked.isOpen()).isFalse();
    }
}
