package com.seungwon.hrreward.attendance.domain;

/**
 * 근무 항목(일정 1건 또는 일정 외 출근 1건)의 상태. 보상 규칙의 입력이 된다.
 * 지각·조퇴·일정 외 여부는 상태와 별개의 플래그다 (지각이면서 조퇴일 수 있다).
 */
public enum WorkStatus {
    /** 일정 있음, 출근 없음, 아직 종료 전 */
    BEFORE_WORK,
    /** 일정 있음, 출근 없음, 종료 시각이 지남 */
    ABSENT,
    /** 출근함, 퇴근 전, 퇴근 가능 시간 이내 */
    WORKING,
    /** 출근함, 퇴근 기록 없이 퇴근 가능 시간이 지났거나 시스템이 닫음 */
    MISSING_CLOCK_OUT,
    /** 퇴근함 */
    COMPLETED
}
