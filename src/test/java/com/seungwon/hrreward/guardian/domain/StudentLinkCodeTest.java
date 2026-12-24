package com.seungwon.hrreward.guardian.domain;

import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 연결 코드: 10자·혼동 문자 없음, 해시만 저장, 7일, 1회용, 폐기
class StudentLinkCodeTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 3, 2, 10, 0);

    private final Student student = Mockito.mock(Student.class);
    private final User manager = Mockito.mock(User.class);
    private final User guardian = Mockito.mock(User.class);

    @Test
    void randomCodesAreTenCharsWithoutConfusingLetters() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            String code = LinkCode.random();
            assertThat(code).hasSize(10).doesNotContainPattern("[01OIL]");
            assertThat(LinkCode.isWellFormed(code)).isTrue();
            seen.add(code);
        }
        assertThat(seen).hasSize(500);
        assertThat(LinkCode.ALPHABET).hasSize(31);
    }

    @Test
    void inputIsNormalizedAndValidated() {
        assertThat(LinkCode.normalize(" abcd-efgh 23 ")).isEqualTo("ABCDEFGH23");
        assertThat(LinkCode.isWellFormed("ABCDEFGH23")).isTrue();
        assertThat(LinkCode.isWellFormed("ABCDEFGH2")).isFalse();      // 9자
        assertThat(LinkCode.isWellFormed("ABCDEFGH20")).isFalse();     // 0은 쓰지 않는다
        assertThat(LinkCode.isWellFormed(LinkCode.normalize(null))).isFalse();
    }

    @Test
    void onlyTheHashIsStoredAndItExpiresAfterSevenDays() {
        StudentLinkCode code = StudentLinkCode.issue(student, "ABCDEFGH23", manager, NOW);

        assertThat(code.getCodeHash()).isEqualTo(SecureTokens.sha256("ABCDEFGH23")).doesNotContain("ABCDEFGH23");
        assertThat(code.getExpiresAt()).isEqualTo(NOW.plusDays(7));
        assertThat(code.isUsable(NOW.plusDays(7).minusSeconds(1))).isTrue();
        assertThat(code.isUsable(NOW.plusDays(7))).isFalse();
        assertThat(code.isOpen()).isTrue(); // 만료돼도 폐기 전까지 학생당 1개 자리를 차지한다
    }

    @Test
    void usedOnce() {
        StudentLinkCode code = StudentLinkCode.issue(student, "ABCDEFGH23", manager, NOW);

        code.use(guardian, NOW.plusHours(1));

        assertThat(code.getUsedBy()).isSameAs(guardian);
        assertThat(code.isUsable(NOW.plusHours(2))).isFalse();
        assertThat(code.isOpen()).isFalse();
        assertThatThrownBy(() -> code.use(guardian, NOW.plusHours(2)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LINK_CODE_INVALID);
    }

    @Test
    void expiredOrRevokedCodeCannotBeUsed() {
        StudentLinkCode expired = StudentLinkCode.issue(student, "ABCDEFGH23", manager, NOW);
        assertThatThrownBy(() -> expired.use(guardian, NOW.plusDays(8))).isInstanceOf(BusinessException.class);

        StudentLinkCode revoked = StudentLinkCode.issue(student, "ABCDEFGH24", manager, NOW);
        revoked.revoke(NOW.plusMinutes(1));
        assertThat(revoked.isOpen()).isFalse();
        assertThatThrownBy(() -> revoked.use(guardian, NOW.plusMinutes(2))).isInstanceOf(BusinessException.class);
    }

    @Test
    void revokingAUsedCodeKeepsItUsed() {
        StudentLinkCode code = StudentLinkCode.issue(student, "ABCDEFGH23", manager, NOW);
        code.use(guardian, NOW);

        code.revoke(NOW.plusMinutes(1));

        assertThat(code.getRevokedAt()).isNull();
        assertThat(code.getUsedAt()).isEqualTo(NOW);
    }
}
