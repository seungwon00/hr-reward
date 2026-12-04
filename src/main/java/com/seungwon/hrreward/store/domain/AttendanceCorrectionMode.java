package com.seungwon.hrreward.store.domain;

/**
 * 직원이 자기 출퇴근 기록을 고칠 때의 처리 방식 (매장 설정).
 * 사장님·매니저가 다른 직원 기록을 고치는 것은 모드와 관계없이 바로 반영된다.
 */
public enum AttendanceCorrectionMode {
    /** 바로 반영. 사장님은 월 마감 때 확인한다 */
    IMMEDIATE,
    /** 대기 요청으로 남고, 사장님·매니저가 승인해야 반영된다 */
    APPROVAL
}
