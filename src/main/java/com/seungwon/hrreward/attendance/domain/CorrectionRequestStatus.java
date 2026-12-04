package com.seungwon.hrreward.attendance.domain;

/** PENDING → APPROVED(반영) / REJECTED / CANCELLED(요청한 본인). 결정된 요청은 다시 바뀌지 않는다 */
public enum CorrectionRequestStatus {
    PENDING, APPROVED, REJECTED, CANCELLED
}
