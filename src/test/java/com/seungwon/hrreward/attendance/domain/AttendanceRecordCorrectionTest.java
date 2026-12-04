package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 원본 보존과 반영 시각: 수정·추가·되돌리기
class AttendanceRecordCorrectionTest {

    private static final LocalDateTime MON_09 = LocalDateTime.of(2030, 1, 7, 9, 0);
    private static final LocalDateTime LATER = MON_09.plusDays(3);

    private final Store store = Store.create("테스트 매장", null, null, null);
    private final User user = User.create("user@test.com", "hash", "홍길동", "010-0000-0000");
    private final StoreMember member = StoreMember.createOwner(store, user, MON_09);
    private final WorkSchedule schedule = WorkSchedule.create(member, MON_09, MON_09.plusHours(9), 60);

    @Test
    void punchStartsWithEffectiveEqualToOriginal() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09.plusMinutes(10));
        record.clockOut(MON_09.plusHours(9));

        assertThat(record.getSource()).isEqualTo(AttendanceSource.PUNCH);
        assertThat(record.getEffectiveClockInAt()).isEqualTo(record.getClockInAt());
        assertThat(record.getEffectiveClockOutAt()).isEqualTo(record.getClockOutAt());
        assertThat(record.isCorrected()).isFalse();
    }

    @Test
    void correctChangesOnlyEffectiveAndJudgementFollows() {
        // 09:10 출근(지각) → 09:00으로 수정하면 지각이 아니다. 원본은 그대로
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09.plusMinutes(10));
        record.clockOut(MON_09.plusHours(9));
        assertThat(evaluate(record).late()).isTrue();

        record.correct(MON_09, MON_09.plusHours(9), LATER);

        assertThat(record.getClockInAt()).isEqualTo(MON_09.plusMinutes(10));
        assertThat(record.getEffectiveClockInAt()).isEqualTo(MON_09);
        assertThat(record.isCorrected()).isTrue();
        assertThat(evaluate(record).late()).isFalse();
        assertThat(evaluate(record).workMinutes()).isEqualTo(8 * 60);
    }

    @Test
    void missedClockOutBecomesCompletedWhenCorrected() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09);
        record.markMissedClockOut(MON_09.plusDays(1));
        assertThat(evaluate(record).status()).isEqualTo(WorkStatus.MISSING_CLOCK_OUT);

        record.correct(MON_09, MON_09.plusHours(9), LATER);

        assertThat(evaluate(record).status()).isEqualTo(WorkStatus.COMPLETED);
        assertThat(record.getMissedClockOutAt()).isNotNull();
        assertThat(record.getClockOutAt()).isNull();
    }

    @Test
    void workingRecordCannotBeCorrected() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09);

        assertError(() -> record.correct(MON_09, MON_09.plusHours(1), MON_09.plusHours(2)),
                ErrorCode.CORRECTION_RECORD_IN_PROGRESS);
    }

    @Test
    void expiredOpenRecordCanBeCorrectedAndRevertedClosesItAsMissed() {
        // 퇴근을 깜빡하고 퇴근 가능 시간이 지났다 → 고칠 수 있다. 되돌리면 다시 열리지 않고 미퇴근으로 닫힌다
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09);
        record.correct(MON_09, MON_09.plusHours(9), LATER);
        assertThat(record.isOpen()).isFalse();

        record.revert(user, LATER);

        assertThat(record.isOpen()).isFalse();
        assertThat(record.getMissedClockOutAt()).isEqualTo(LATER);
        assertThat(evaluate(record).status()).isEqualTo(WorkStatus.MISSING_CLOCK_OUT);
        assertThat(record.isCorrected()).isFalse();
    }

    @Test
    void revertRestoresOriginal() {
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, MON_09.plusMinutes(10));
        record.clockOut(MON_09.plusHours(9));
        record.correct(MON_09, MON_09.plusHours(9), LATER);

        record.revert(user, LATER);

        assertThat(record.getEffectiveClockInAt()).isEqualTo(MON_09.plusMinutes(10));
        assertThat(record.isCorrected()).isFalse();
        assertThat(evaluate(record).late()).isTrue();
        assertError(() -> record.revert(user, LATER), ErrorCode.ATTENDANCE_RECORD_NOT_CORRECTED);
    }

    @Test
    void addedRecordHasNoOriginalAndRevertVoidsIt() {
        AttendanceRecord record = AttendanceRecord.add(member, null, MON_09, MON_09.plusHours(4));

        assertThat(record.getSource()).isEqualTo(AttendanceSource.MANUAL);
        assertThat(record.getClockInAt()).isNull();
        assertThat(record.isCorrected()).isTrue();
        assertThat(record.isOpen()).isFalse();

        record.revert(user, LATER);

        assertThat(record.isVoided()).isTrue();
        assertThat(record.getVoidedBy()).isSameAs(user);
        assertError(() -> record.correct(MON_09, MON_09.plusHours(1), LATER), ErrorCode.ATTENDANCE_RECORD_NOT_FOUND);
    }

    @Test
    void addedRecordSnapshotsStoreGraceAtAddTime() {
        store.changeAttendanceGrace(15, 10);
        AttendanceRecord record = AttendanceRecord.add(member, schedule, MON_09, MON_09.plusHours(9));
        store.changeAttendanceGrace(0, 0);

        assertThat(record.toPunch().grace()).isEqualTo(new WorkStatusPolicy.Grace(15, 10));
    }

    @Test
    void attributedDateFollowsScheduleOrEffectiveClockIn() {
        AttendanceRecord unscheduled = AttendanceRecord.clockIn(member, null, MON_09.withHour(23).withMinute(50));
        unscheduled.clockOut(MON_09.plusDays(1).withHour(1));

        unscheduled.correct(MON_09.plusDays(1).withHour(0).withMinute(10), MON_09.plusDays(1).withHour(1), LATER);

        assertThat(unscheduled.attributedDate()).isEqualTo(LocalDate.of(2030, 1, 8));
        assertThat(AttendanceRecord.attributedDate(schedule, MON_09.plusDays(5))).isEqualTo(LocalDate.of(2030, 1, 7));
    }

    private static WorkStatusPolicy.Result evaluate(AttendanceRecord record) {
        WorkSchedule s = record.getSchedule();
        return WorkStatusPolicy.evaluate(s == null ? null
                        : new WorkStatusPolicy.Shift(s.getStartAt(), s.getEndAt(), s.getBreakMinutes()),
                record.toPunch(), LATER);
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(code);
    }
}
