package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.VisitAction;

import java.time.LocalDateTime;

/**
 * 태블릿 등원·하원 확정 결과: 이름과 시각, 기록한 방문 (포인트 적립 출처)
 */
public record VisitResultResponse(Long studentId, String studentName, VisitAction action, LocalDateTime at,
                                  Long visitId) {
}
