package com.seungwon.hrreward.studentattendance.domain;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/**
 * 출석 횟수 (설계 academy.md 5.4). 출석 1회 = 수업이 있는 날 중 그 수업에 연결된 방문이 있는 날 하루.
 * 지각·조퇴·출석 인정 포함, 사유 결석 제외. 등원해서 수업 중(IN_CLASS)이면 그 순간부터 센다.
 * 개근: 그달 회차가 1개 이상이고 결석이 없다 (사유 결석은 결석이 아님, 지각·조퇴 허용)
 */
public final class AttendanceCount {

    public static final Set<SessionStatus> ATTENDED = EnumSet.of(SessionStatus.IN_CLASS, SessionStatus.PRESENT,
            SessionStatus.LATE, SessionStatus.EARLY_LEAVE, SessionStatus.PRESENT_OVERRIDE);

    private AttendanceCount() {
    }

    public static int attendanceDays(Collection<JudgedSession> sessions) {
        return (int) sessions.stream()
                .filter(s -> ATTENDED.contains(s.outcome().status()))
                .map(s -> s.session().date())
                .distinct()
                .count();
    }

    public static boolean perfect(Collection<JudgedSession> sessions) {
        return !sessions.isEmpty()
                && sessions.stream().noneMatch(s -> s.outcome().status() == SessionStatus.ABSENT);
    }
}
