package com.seungwon.hrreward.studentattendance.domain;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 학생의 그날 "지금 상태" (오늘 출석 보드). 수업 회차와 상관없이 그날 방문만 본다:
 * 수업 시작 60분보다 일찍 와서 아직 회차에 연결되지 않아도 학원에 있으면 "학원에 있음".
 *
 * @param checkInAt  IN_ACADEMY: 지금 열린 방문의 등원 시각
 * @param checkOutAt LEFT: 마지막 하원 시각 (하원 기록 없이 닫혔으면 null)
 */
public record DayPresence(PresenceState state, LocalDateTime checkInAt, LocalDateTime checkOutAt) {

    /** @param visits 그날 등원한 방문 (무효 제외) */
    public static DayPresence of(List<VisitSpan> visits, LocalDateTime now) {
        Optional<VisitSpan> open = visits.stream()
                .filter(v -> v.checkOut() == null && !StudentSessionPolicy.isMissedCheckOut(v, now))
                .max(Comparator.comparing(VisitSpan::checkIn));
        if (open.isPresent()) {
            return new DayPresence(PresenceState.IN_ACADEMY, open.get().checkIn(), null);
        }
        return visits.stream()
                .max(Comparator.comparing(VisitSpan::checkIn))
                .map(last -> new DayPresence(PresenceState.LEFT, last.checkIn(), last.checkOut()))
                .orElse(new DayPresence(PresenceState.NOT_YET, null, null));
    }
}
