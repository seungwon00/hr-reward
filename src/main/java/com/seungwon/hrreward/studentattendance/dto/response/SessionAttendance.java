package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.SessionMarkType;
import com.seungwon.hrreward.studentattendance.domain.SessionOutcome;
import com.seungwon.hrreward.studentattendance.domain.SessionStatus;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionMark;

import java.time.LocalDateTime;

/**
 * 학생 한 명의 회차 하나 판정 (보드·달력 공통)
 *
 * @param checkInAt  회차에 연결된 첫 등원
 * @param checkOutAt 마지막 하원 (아직 안이거나 하원 기록 없음이면 null)
 */
public record SessionAttendance(SessionStatus status, boolean late, boolean earlyLeave, boolean missingCheckOut,
                                LocalDateTime checkInAt, LocalDateTime checkOutAt,
                                Long markId, SessionMarkType markType, String markMemo) {

    public static SessionAttendance of(SessionOutcome outcome, StudentSessionMark mark) {
        return new SessionAttendance(outcome.status(), outcome.late(), outcome.earlyLeave(), outcome.missingCheckOut(),
                outcome.firstCheckIn(), outcome.lastCheckOut(),
                mark == null ? null : mark.getId(), mark == null ? null : mark.getType(),
                mark == null ? null : mark.getMemo());
    }
}
