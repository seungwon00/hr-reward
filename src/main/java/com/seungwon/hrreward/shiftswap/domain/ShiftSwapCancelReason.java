package com.seungwon.hrreward.shiftswap.domain;

// USER만 사람이 취소한 것이고, 나머지는 일정 변경에 따른 자동 취소다 (취소한 사람 없음)
public enum ShiftSwapCancelReason {
    USER, SCHEDULE_CHANGED, SCHEDULE_DELETED, MEMBER_LEFT
}
