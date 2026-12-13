package com.seungwon.hrreward.shiftswap.domain;

/**
 * OPEN → TAKEN(→ REVERTED) | CANCELLED | EXPIRED.
 * EXPIRED는 마감 때만 DB에 기록하고, 그 전에는 시작 시각이 지난 OPEN을 조회할 때 EXPIRED로 보여 준다
 */
public enum ShiftSwapStatus {
    OPEN, TAKEN, CANCELLED, EXPIRED, REVERTED
}
