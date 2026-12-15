package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.VisitAction;

import java.time.LocalDateTime;

/**
 * 태블릿 결과 화면: 이름과 등원·하원 시각. 포인트·다음 보상까지 남은 횟수는 포인트 PR에서 붙인다
 */
public record VisitResultResponse(String studentName, VisitAction action, LocalDateTime at) {
}
