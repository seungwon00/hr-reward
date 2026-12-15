package com.seungwon.hrreward.kiosk.dto.response;

import com.seungwon.hrreward.studentattendance.domain.VisitAction;
import com.seungwon.hrreward.studentpoint.dto.response.KioskPoints;

import java.time.LocalDateTime;

/**
 * 태블릿 결과 화면: 이름, 등원·하원 시각, 포인트 (학원 설정 "태블릿에 포인트 보여 주기"가 꺼져 있으면 null)
 */
public record KioskConfirmResponse(String studentName, VisitAction action, LocalDateTime at, KioskPoints points) {
}
