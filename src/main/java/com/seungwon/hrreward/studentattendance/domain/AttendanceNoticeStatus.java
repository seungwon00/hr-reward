package com.seungwon.hrreward.studentattendance.domain;

/** PENDING: 처리 전(보호자가 취소 가능) / CANCELLED: 보호자 취소 / CONFIRMED: 원장·실장 확인 / REJECTED: 반려 */
public enum AttendanceNoticeStatus {
    PENDING,
    CANCELLED,
    CONFIRMED,
    REJECTED
}
