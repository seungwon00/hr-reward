package com.seungwon.hrreward.schedule.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(9), 60);

        assertThat(schedule.getStore()).isSameAs(store);
        assertThat(schedule.getMember()).isSameAs(member);
        assertThat(schedule.getStartAt()).isEqualTo(MON_09);
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(9));
        assertThat(schedule.getBreakMinutes()).isEqualTo(60);
    }

    @Test
    void workMinutesExcludesBreak() {
        assertThat(WorkSchedule.create(member, MON_09, MON_09.plusHours(9), 60).workMinutes()).isEqualTo(480);
        assertThat(WorkSchedule.create(member, MON_09, MON_09.plusHours(4), 0).workMinutes()).isEqualTo(240);
    }

    @Test
    void overnightShiftEndsOnNextDay() {
        LocalDateTime start = LocalDateTime.of(2030, 1, 7, 22, 0);

        WorkSchedule schedule = WorkSchedule.create(member, start, start.plusHours(8), 30);

        assertThat(schedule.getEndAt()).isEqualTo(LocalDateTime.of(2030, 1, 8, 6, 0));
        assertThat(schedule.workMinutes()).isEqualTo(450);
    }

    @Test
    void maxLengthIs24Hours() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(24), 0);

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
        assertError(() -> WorkSchedule.create(member, start, end, 0), ErrorCode.SCHEDULE_INVALID_RANGE);
    }

    // 4시간 근무: 휴게는 0 ~ 239분
    @ParameterizedTest(name = "휴게 {0}분")
    @ValueSource(ints = {-1, 240, 300})
    void breakMustBeNonNegativeAndShorterThanShift(int breakMinutes) {
        assertError(() -> WorkSchedule.create(member, MON_09, MON_09.plusHours(4), breakMinutes),
                ErrorCode.SCHEDULE_INVALID_BREAK);
    }

    @Test
    void breakBelowLegalMinimumIsAllowed() {
        // 8시간 근무에 휴게 0분: 법정 최소(1시간) 미만이지만 저장은 허용한다 (경고는 화면에서)
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8), 0);

        assertThat(schedule.getBreakMinutes()).isZero();
        assertThat(WorkSchedule.create(member, MON_09, MON_09.plusHours(4), 239).workMinutes()).isEqualTo(1);
    }

    @Test
    void rescheduleChangesTimesAndBreak() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8), 30);

        schedule.reschedule(MON_09.plusHours(1), MON_09.plusHours(10), 60);

        assertThat(schedule.getStartAt()).isEqualTo(MON_09.plusHours(1));
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(10));
        assertThat(schedule.getBreakMinutes()).isEqualTo(60);
    }

    @Test
    void rescheduleValidatesAndKeepsOriginal() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8), 30);

        assertError(() -> schedule.reschedule(MON_09, MON_09.minusHours(1), 0), ErrorCode.SCHEDULE_INVALID_RANGE);
        // 근무를 줄이면서 휴게가 근무 길이 이상이 되는 경우
        assertError(() -> schedule.reschedule(MON_09, MON_09.plusMinutes(30), 30), ErrorCode.SCHEDULE_INVALID_BREAK);
        assertThat(schedule.getStartAt()).isEqualTo(MON_09);
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(8));
        assertThat(schedule.getBreakMinutes()).isEqualTo(30);
    }

    @Test
    void copyAfterDaysKeepsMemberTimeOfDayAndBreak() {
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8), 45);

        WorkSchedule copy = schedule.copyAfterDays(7, member);

        assertThat(copy).isNotSameAs(schedule);
        assertThat(copy.getMember()).isSameAs(member);
        assertThat(copy.getStartAt()).isEqualTo(MON_09.plusDays(7));
        assertThat(copy.getEndAt()).isEqualTo(MON_09.plusDays(7).plusHours(8));
        assertThat(copy.getBreakMinutes()).isEqualTo(45);
    }

    @Test
    void copyAfterDaysCanGoToAnotherMemberOfSameStore() {
        StoreMember original = StoreMember.apply(store, User.create("a@test.com", "hash", "원래", "010-0000-0001"));
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8), 0);

        assertThat(schedule.copyAfterDays(7, original).getMember()).isSameAs(original);
    }

    @Test
    void reassignToChangesOnlyAssignee() {
        StoreMember taker = StoreMember.apply(store, User.create("b@test.com", "hash", "대타", "010-0000-0002"));
        WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(8), 30);

        schedule.reassignTo(taker);

        assertThat(schedule.getMember()).isSameAs(taker);
        assertThat(schedule.getStore()).isSameAs(store);
        assertThat(schedule.getStartAt()).isEqualTo(MON_09);
        assertThat(schedule.getEndAt()).isEqualTo(MON_09.plusHours(8));
        assertThat(schedule.getBreakMinutes()).isEqualTo(30);
    }

    private static void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(errorCode);
    }
}
