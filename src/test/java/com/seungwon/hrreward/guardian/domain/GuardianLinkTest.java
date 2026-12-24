package com.seungwon.hrreward.guardian.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 보호자 연결 상태 전이: 연결 → 보호자 해제 / 원장 해제. 해제한 연결은 다시 해제·읽음 처리할 수 없다
class GuardianLinkTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 3, 2, 10, 0);

    private final Student student = Mockito.mock(Student.class);
    private final User guardian = Mockito.mock(User.class);
    private final User manager = Mockito.mock(User.class);

    @Test
    void newLinkIsActiveAndUnreadCountsFromLinkTime() {
        GuardianLink link = GuardianLink.link(student, guardian, NOW);

        assertThat(link.isActive()).isTrue();
        assertThat(link.getStatus()).isEqualTo(GuardianLinkStatus.ACTIVE);
        assertThat(link.getLinkedAt()).isEqualTo(NOW);
        assertThat(link.seenUntil()).isEqualTo(NOW);

        link.markSeen(NOW.plusHours(1));
        assertThat(link.seenUntil()).isEqualTo(NOW.plusHours(1));
    }

    @Test
    void guardianRevokesWithoutManager() {
        GuardianLink link = GuardianLink.link(student, guardian, NOW);

        link.revokeByGuardian(NOW.plusDays(1));

        assertThat(link.isActive()).isFalse();
        assertThat(link.getRevokeSource()).isEqualTo(GuardianLinkRevokeSource.GUARDIAN);
        assertThat(link.getRevokedBy()).isNull();
        assertThat(link.getRevokedAt()).isEqualTo(NOW.plusDays(1));
    }

    @Test
    void academyRevokeRecordsWho() {
        GuardianLink link = GuardianLink.link(student, guardian, NOW);

        link.revokeByAcademy(manager, NOW.plusDays(1));

        assertThat(link.getStatus()).isEqualTo(GuardianLinkStatus.REVOKED);
        assertThat(link.getRevokeSource()).isEqualTo(GuardianLinkRevokeSource.ACADEMY);
        assertThat(link.getRevokedBy()).isSameAs(manager);
    }

    @Test
    void revokedLinkCannotBeRevokedOrSeenAgain() {
        GuardianLink link = GuardianLink.link(student, guardian, NOW);
        link.revokeByGuardian(NOW);

        assertThatThrownBy(() -> link.revokeByAcademy(manager, NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.GUARDIAN_LINK_NOT_FOUND);
        assertThatThrownBy(() -> link.revokeByGuardian(NOW)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> link.markSeen(NOW)).isInstanceOf(BusinessException.class);
    }
}
