package com.seungwon.hrreward.schedule.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkScheduleTest {

    private static final LocalDateTime MON_09 = LocalDateTime.of(2030, 1, 7, 9, 0);

    private final Store store = Store.create("테스트 매장", null, null, null);
    private final StoreMember member = StoreMember.createOwner(store,
            User.create("user@test.com", "hash", "홍길동", "010-0000-0000"), MON_09);

    @Test
    void createBelongsToMemberStore() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8));

        assertThat(schedule.getStore()).isSameAs(store);
        assertThat(schedule.getMember()).isSameAs(member);
        assertThat(schedule.getStartAt()).isEqualTo(MON_09);
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(8));
    }

    @Test
    void overnightShiftEndsOnNextDay() {
        LocalDateTime start = LocalDateTime.of(2030, 1, 7, 22, 0);

        WorkSchedule schedule = WorkSchedule.create(member, start, start.plusHours(8));

        assertThat(schedule.getEndAt()).isEqualTo(LocalDateTime.of(2030, 1, 8, 6, 0));
    }

    @Test
    void maxLengthIs24Hours() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(24));

        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusDays(1));
    }

    @ParameterizedTest(name = "{0} ~ {1}")
    @CsvSource({
            "2030-01-07T09:00, 2030-01-07T09:00",    // 길이 0
            "2030-01-07T09:00, 2030-01-07T08:00",    // 종료가 시작보다 이름
            "2030-01-07T09:00, 2030-01-08T09:01",    // 24시간 초과
            "2030-01-07T09:00:30, 2030-01-07T18:00", // 초 단위
            "2030-01-07T09:00, 2030-01-07T18:00:01",
    })
    void invalidRangeIsRejected(LocalDateTime start, LocalDateTime end) {
        assertThatThrownBy(() -> WorkSchedule.create(member, start, end))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SCHEDULE_INVALID_RANGE);
    }

    @Test
    void rescheduleChangesTimes() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8));

        schedule.reschedule(MON_09.plusHours(1), MON_09.plusHours(10));

        assertThat(schedule.getStartAt()).isEqualTo(MON_09.plusHours(1));
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(10));
    }

    @Test
    void rescheduleValidatesRangeAndKeepsOriginal() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8));

        assertThatThrownBy(() -> schedule.reschedule(MON_09, MON_09.minusHours(1)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SCHEDULE_INVALID_RANGE);
        assertThat(schedule.getStartAt()).isEqualTo(MON_09);
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(8));
    }

    @Test
    void copyAfterDaysKeepsMemberAndTimeOfDay() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8));

        WorkSchedule copy = schedule.copyAfterDays(7);

        assertThat(copy).isNotSameAs(schedule);
        assertThat(copy.getMember()).isSameAs(member);
        assertThat(copy.getStartAt()).isEqualTo(MON_09.plusDays(7));
        assertThat(copy.getEndAt()).isEqualTo(MON_09.plusDays(7).plusHours(8));
    }
}
