package com.seungwon.hrreward.kiosk.dto.response;

import com.seungwon.hrreward.studentattendance.domain.VisitAction;

/**
 * PIN이 맞으면 "김민준 등원할까요?"를 물어볼 정보. confirmId로 30초 안에 확정하거나 취소한다
 */
public record KioskLookupResponse(String confirmId, String studentName, VisitAction action, int expiresInSeconds) {
}
