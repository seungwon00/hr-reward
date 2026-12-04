package com.seungwon.hrreward.attendance.domain;

public enum CorrectionRequestType {
    /** 기존 기록의 출근·퇴근 시각 수정 */
    EDIT,
    /** 기록이 없는 근무를 새로 추가 */
    ADD
}
