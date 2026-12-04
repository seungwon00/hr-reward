package com.seungwon.hrreward.attendance.domain;

/** 수정 사유 빠른 선택. 아무것도 고르지 않아도(null) 된다 */
public enum CorrectionReason {
    /** 출근 버튼 깜빡함 */
    FORGOT_CLOCK_IN,
    /** 퇴근 버튼 깜빡함 */
    FORGOT_CLOCK_OUT,
    /** 시각을 잘못 눌렀음 */
    WRONG_TIME,
    /** 기타 */
    OTHER
}
