package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AttendanceRecordTest {

    private static final LocalDateTime MON_09 = LocalDateTime.of(2030, 1, 7, 9, 0);

    private final Store store = Store.create("테스트 매장", null, null, null);
    private final StoreMember member = StoreMember.createOwner(store,
            User.create("user@test.com", "hash", "홍길동", "010-0000-0000"), MON_09);
    private final WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(9), 60);

    @Test
    void clockInKeepsOriginalTimeAndSchedule() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09.plusSeconds(30));

        assertThat(record.getStore()).isSameAs(store);
        assertThat(record.getSchedule()).isSameAs(schedule);
        assertThat(record.getClockInAt()).isEqualTo(MON_09.plusSeconds(30));
        assertThat(record.isOpen()).isTrue();
    }

    @Test
    void clockInSnapshotsStoreGrace() {
        store.changeAttendanceGrace(10, 3);
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09);

        store.changeAttendanceGrace(0, 0);

        assertThat(record.getLateGraceMinutes()).isEqualTo(10);
        assertThat(record.getEarlyLeaveGraceMinutes()).isEqualTo(3);
        assertThat(record.toPunch().grace()).isEqualTo(new WorkStatusPolicy.Grace(10, 3));
    }

    @Test
    void clockOutOnlyOnce() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09);

        record.clockOut(MON_09.plusHours(9));

        assertThat(record.getClockOutAt()).isEqualTo(MON_09.plusHours(9));
        assertThat(record.isOpen()).isFalse();
        // 원본 퇴근 시각은 덮어쓰지 않는다
        assertError(() -> record.clockOut(MON_09.plusHours(10)), ErrorCode.NOT_CLOCKED_IN);
        assertThat(record.getClockOutAt()).isEqualTo(MON_09.plusHours(9));
    }

    @Test
    void clockOutAfterExpiryIsRejected() {
        AttendanceRecord scheduled = AttendanceRecord.clockIn(member, schedule, MON_09);
        AttendanceRecord unscheduled = AttendanceRecord.clockIn(member, null, MON_09);

        // 일정 종료(18:00) + 6시간 = 다음 날 00:00까지
        scheduled.clockOut(MON_09.plusHours(15));
        assertError(() -> unscheduled.clockOut(MON_09.plusHours(16).plusMinutes(1)), ErrorCode.CLOCK_OUT_EXPIRED);
        assertThat(unscheduled.isOpen()).isTrue();
    }

    @Test
    void expiredRecordIsExpiredAfterDeadline() {
        AttendanceRecord scheduled = AttendanceRecord.clockIn(member, schedule, MON_09);

        assertThat(scheduled.isExpired(MON_09.plusHours(15))).isFalse();
        assertThat(scheduled.isExpired(MON_09.plusHours(15).plusSeconds(1))).isTrue();
    }

    @Test
    void markMissedClockOutClosesWithoutClockOutTime() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09);

        record.markMissedClockOut(MON_09.plusDays(1));

        assertThat(record.isOpen()).isFalse();
        assertThat(record.getClockOutAt()).isNull();
        assertThat(record.getMissedClockOutAt()).isEqualTo(MON_09.plusDays(1));
        assertError(() -> record.clockOut(MON_09.plusDays(1)), ErrorCode.NOT_CLOCKED_IN);
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(errorCode);
    }
}
