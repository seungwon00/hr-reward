package com.seungwon.hrreward.studentattendance.domain;

import com.seungwon.hrreward.student.domain.PlannedSession;

/** 수업 회차 하나와 그 판정 */
public record JudgedSession(PlannedSession session, SessionOutcome outcome) {
}
