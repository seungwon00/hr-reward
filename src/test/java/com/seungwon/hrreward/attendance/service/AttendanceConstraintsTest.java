package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.repository.AttendanceRecordRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.schedule.repository.WorkScheduleRepository;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.repository.StoreMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// #37: 출근 저장 때 DB 제약 위반을 제약별로 맞는 에러로 바꾼다. 직원 행 락이 막아 평소엔 안 생기는 경로라
// 실제 MySQL에 일부러 위반하는 기록을 저장해 받은 예외로 확인한다 (정상 출근 흐름은 ClockInConcurrencyTest 등에서 그대로)
class AttendanceConstraintsTest extends AttendanceApiTestSupport {

    private static final LocalDateTime NOW = LocalDateTime.parse("2030-01-07T08:55:00");

    @Autowired
    private AttendanceRecordRepository recordRepository;
    @Autowired
    private StoreMemberRepository storeMemberRepository;
    @Autowired
    private WorkScheduleRepository scheduleRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private AttendanceService attendanceService;

    private Long storeId;
    private Long employee;
    private Long memberId;
    private Long scheduleId;

    @BeforeEach
    void setUpShift() throws Exception {
        Long owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        memberId = addActiveEmployee(storeId, owner, employee);
        scheduleId = createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
        now("2030-01-07T08:55:00");
    }

    /** 제약을 건너뛰고 기록을 바로 저장해 DB가 던진 예외를 돌려준다 */
    private DataIntegrityViolationException saveViolating(Long linkedScheduleId) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                StoreMember member = storeMemberRepository.findById(memberId).orElseThrow();
                WorkSchedule schedule = linkedScheduleId == null ? null : scheduleRepository.findById(linkedScheduleId).orElseThrow();
                recordRepository.saveAndFlush(AttendanceRecord.clockIn(member, schedule, NOW));
            });
        } catch (DataIntegrityViolationException e) {
            return e;
        }
        throw new AssertionError("제약 위반이 일어나지 않았다");
    }

    private static ErrorCode codeOf(RuntimeException e) {
        assertThat(e).isInstanceOf(BusinessException.class);
        return ((BusinessException) e).getErrorCode();
    }

    @Test
    void secondOpenRecordIsAlreadyClockedIn() throws Exception {
        clockInOk(employee, storeId);

        DataIntegrityViolationException e = saveViolating(null);

        assertThat(AttendanceConstraints.constraintName(e)).isEqualTo(AttendanceConstraints.OPEN_MEMBER);
        assertThat(codeOf(AttendanceConstraints.translate(e))).isEqualTo(ErrorCode.ALREADY_CLOCKED_IN);
    }

    @Test
    void secondRecordOnTheSameScheduleIsScheduleAlreadyHasAttendance() throws Exception {
        clockInOk(employee, storeId);
        now("2030-01-07T18:00:00");
        clockOut(employee, storeId);

        // 열린 기록은 없고(퇴근함), 같은 일정에 두 번째 유효 기록
        DataIntegrityViolationException e = saveViolating(scheduleId);

        assertThat(AttendanceConstraints.constraintName(e)).isEqualTo(AttendanceConstraints.ACTIVE_SCHEDULE);
        assertThat(codeOf(AttendanceConstraints.translate(e))).isEqualTo(ErrorCode.SCHEDULE_ALREADY_HAS_ATTENDANCE);
    }

    @Test
    void otherViolationsAreNotHiddenAsAlreadyClockedIn() {
        // 지워진 일정에 연결하려다 FK 위반: 예전에는 "이미 출근한 상태"로 나갔다
        DataIntegrityViolationException e;
        try {
            transactionTemplate.executeWithoutResult(status -> {
                StoreMember member = storeMemberRepository.findById(memberId).orElseThrow();
                WorkSchedule schedule = scheduleRepository.findById(scheduleId).orElseThrow();
                jdbcTemplate.update("DELETE FROM work_schedules WHERE id = ?", scheduleId);
                recordRepository.saveAndFlush(AttendanceRecord.clockIn(member, schedule, NOW));
            });
            throw new AssertionError("제약 위반이 일어나지 않았다");
        } catch (DataIntegrityViolationException caught) {
            e = caught;
        }

        assertThat(AttendanceConstraints.translate(e)).isSameAs(e);
    }

    @Test
    void normalClockInStillWorksAndARepeatIsAlreadyClockedIn() throws Exception {
        clockInOk(employee, storeId);

        assertThatThrownBy(() -> clockInOrThrow())
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.ALREADY_CLOCKED_IN);
    }

    private void clockInOrThrow() {
        attendanceService.clockIn(storeId, employee);
    }
}
