package com.seungwon.hrreward.attendance.domain;

/** 직원의 수정이 바로 반영되지 않고 승인 요청이 된 이유 */
public enum CorrectionPendingReason {
    /** 매장 수정 방식이 "승인 후 반영" */
    APPROVAL_MODE,
    /** 사장님·매니저가 직접 고치거나 되돌린 기록이라 매장 모드와 관계없이 승인이 필요하다 */
    MANAGER_REVIEWED
}
