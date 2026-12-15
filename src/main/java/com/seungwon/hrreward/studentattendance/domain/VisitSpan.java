package com.seungwon.hrreward.studentattendance.domain;

import java.time.LocalDateTime;

/**
 * 판정에 쓰는 방문 하나 (무효 처리된 방문은 넣지 않는다). 원장 수정이 반영된 effective 시각.
 *
 * @param checkOut     null이면 아직 안에 있거나(열림) 하원 기록 없이 닫힌 방문
 * @param missedCheckOut 하원 기록 없이 닫혔다 (등원한 날 23:59까지 하원이 없었음)
 */
public record VisitSpan(LocalDateTime checkIn, LocalDateTime checkOut, boolean missedCheckOut) {
}
