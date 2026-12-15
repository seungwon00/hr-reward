package com.seungwon.hrreward.studentattendance.domain;

import java.time.LocalDateTime;

/**
 * 회차 하나의 판정 결과.
 *
 * @param firstCheckIn    회차에 연결된 가장 이른 등원
 * @param lastCheckOut    회차에 연결된 마지막 방문의 하원 (아직 안에 있거나 하원 기록이 없으면 null)
 * @param missingCheckOut 마지막 방문이 하원 기록 없이 닫혔다 ("하원 기록 없음")
 */
public record SessionOutcome(SessionStatus status, boolean late, boolean earlyLeave, boolean missingCheckOut,
                             LocalDateTime firstCheckIn, LocalDateTime lastCheckOut) {
}
