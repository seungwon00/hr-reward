package com.seungwon.hrreward.attendance.domain;

/** 출퇴근 기록 이력의 행동 */
public enum CorrectionAction {
    /** 바로 반영된 수정 */
    EDITED,
    /** 바로 반영된 추가 */
    ADDED,
    /** 승인 요청 */
    REQUESTED,
    /** 요청 승인 (기록에 반영) */
    APPROVED,
    REJECTED,
    /** 요청한 본인이 취소 */
    CANCELLED,
    /** 원본으로 되돌림 */
    REVERTED,
    /** 추가했던 기록을 되돌려 무효 처리 */
    VOIDED
}
