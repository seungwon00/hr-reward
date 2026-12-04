package com.seungwon.hrreward.attendance.domain;

/** 출퇴근 기록이 생긴 방법 */
public enum AttendanceSource {
    /** 출근 버튼으로 찍음. 원본 시각이 있다 */
    PUNCH,
    /** 나중에 추가함 (출근 버튼을 깜빡함). 원본 시각이 없다 */
    MANUAL
}
