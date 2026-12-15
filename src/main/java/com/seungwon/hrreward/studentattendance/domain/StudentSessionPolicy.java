package com.seungwon.hrreward.studentattendance.domain;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * 학생 수업 회차 판정 (설계 academy.md 5.2). 조회 시점에 계산하는 순수 함수 — 저장하지 않는다.
 * <ul>
 *   <li>시각은 분 단위로 자른다 (직원 출퇴근 WorkStatusPolicy와 같음)</li>
 *   <li>회차에 연결되는 방문: [등원, 하원]이 [수업 시작 − 60분, 수업 종료)와 겹치는 것. 수업이 끝난 뒤(종료 시각 포함) 등원은 연결되지 않는다.
 *       아직 안에 있는 방문은 지금까지, 하원 기록 없이 닫힌 방문은 수업 종료까지(그날 23:59를 넘지 않음) 있었다고 본다</li>
 *   <li>여러 방문이 연결되면 가장 이른 등원·마지막 방문의 하원으로 본다 (중간 외출 무시). 연달은 두 수업은 방문 하나로 둘 다 출석</li>
 *   <li>지각: 첫 등원 &gt; 시작 + 지각 허용. 조퇴: 하원 &lt; 종료 − 조퇴 허용 (하원 기록이 없으면 조퇴로 보지 않는다). 둘 다일 수 있다</li>
 *   <li>하원 누락: 등원한 날 23:59까지 하원이 없으면 하원 기록 없음. 출석으로 두고 missingCheckOut 표시</li>
 *   <li>원장 표시가 우선: 사유 결석(EXCUSED)은 결석·지각·조퇴보다 앞서고, 출석 인정(PRESENT_OVERRIDE)은 방문이 없어도 출석</li>
 * </ul>
 */
public final class StudentSessionPolicy {

    /** 수업 시작 이만큼 전부터의 등원을 그 수업 출석으로 본다 */
    public static final int EARLY_ARRIVAL_MINUTES = 60;
    /** 하원 없이 이 시각을 넘기면 하원 기록 없음 (등원한 날 기준) */
    public static final LocalTime CHECK_OUT_DEADLINE = LocalTime.of(23, 59);

    private StudentSessionPolicy() {
    }

    public static SessionOutcome evaluate(LocalDateTime sessionStart, LocalDateTime sessionEnd, List<VisitSpan> visits,
                                          SessionMarkType mark, int lateGraceMinutes, int earlyLeaveGraceMinutes,
                                          LocalDateTime now) {
        LocalDateTime start = minutes(sessionStart);
        LocalDateTime end = minutes(sessionEnd);
        LocalDateTime current = minutes(now);

        List<Span> connected = visits.stream()
                .map(v -> Span.of(v, end, current))
                .filter(s -> s.in().isBefore(end) && !s.until().isBefore(start.minusMinutes(EARLY_ARRIVAL_MINUTES)))
                .sorted(Comparator.comparing(Span::in))
                .toList();

        LocalDateTime firstIn = connected.isEmpty() ? null : connected.getFirst().in();
        Span latest = connected.isEmpty() ? null : connected.getLast();
        LocalDateTime lastOut = latest == null ? null : latest.out();
        boolean missing = latest != null && latest.missing();

        if (mark == SessionMarkType.EXCUSED) {
            return new SessionOutcome(SessionStatus.EXCUSED, false, false, missing, firstIn, lastOut);
        }
        if (mark == SessionMarkType.PRESENT_OVERRIDE) {
            return new SessionOutcome(SessionStatus.PRESENT_OVERRIDE, false, false, missing, firstIn, lastOut);
        }
        if (connected.isEmpty()) {
            SessionStatus status = current.isBefore(start) ? SessionStatus.UPCOMING
                    : current.isBefore(end) ? SessionStatus.NOT_ARRIVED
                    : SessionStatus.ABSENT;
            return new SessionOutcome(status, false, false, false, null, null);
        }

        boolean late = firstIn.isAfter(start.plusMinutes(lateGraceMinutes));
        boolean stillIn = latest.open();
        boolean earlyLeave = lastOut != null && lastOut.isBefore(end.minusMinutes(earlyLeaveGraceMinutes));
        SessionStatus status;
        if (stillIn && current.isBefore(end)) {
            status = SessionStatus.IN_CLASS;
        } else if (late) {
            status = SessionStatus.LATE;
        } else if (earlyLeave) {
            status = SessionStatus.EARLY_LEAVE;
        } else {
            status = SessionStatus.PRESENT;
        }
        return new SessionOutcome(status, late, earlyLeave, missing, firstIn, lastOut);
    }

    /** 이 방문이 하원 기록 없이 끝났는지 (이미 닫혔거나, 등원한 날이 지났는데 아직 열려 있음) */
    public static boolean isMissedCheckOut(VisitSpan visit, LocalDateTime now) {
        return visit.checkOut() == null
                && (visit.missedCheckOut() || visit.checkIn().toLocalDate().isBefore(now.toLocalDate()));
    }

    private static LocalDateTime minutes(LocalDateTime time) {
        return time.truncatedTo(ChronoUnit.MINUTES);
    }

    /**
     * @param until 겹침 판단에 쓰는 끝: 하원 / 아직 안이면 지금 / 하원 누락이면 수업 종료(등원한 날 23:59까지)
     * @param out   실제 하원 (없으면 null)
     */
    private record Span(LocalDateTime in, LocalDateTime out, LocalDateTime until, boolean open, boolean missing) {

        static Span of(VisitSpan visit, LocalDateTime sessionEnd, LocalDateTime now) {
            LocalDateTime in = minutes(visit.checkIn());
            if (visit.checkOut() != null) {
                LocalDateTime out = minutes(visit.checkOut());
                return new Span(in, out, out, false, false);
            }
            if (isMissedCheckOut(visit, now)) {
                LocalDateTime deadline = in.toLocalDate().atTime(CHECK_OUT_DEADLINE);
                return new Span(in, null, sessionEnd.isBefore(deadline) ? sessionEnd : deadline, false, true);
            }
            return new Span(in, null, now, true, false);
        }
    }
}
