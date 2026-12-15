package com.seungwon.hrreward.studentpoint.domain;

/**
 * 보상 규칙이 세는 것 (설계 academy.md 5.6). 숙제 등은 값과 StudentMetricSource 구현만 더한다
 */
public enum StudentRewardMetric {
    /** 출석한 날 수 (수업 있는 날 등원 1일 = 1회) */
    ATTENDANCE_DAYS,
    /** 개근한 달 (학생 월 마감에서만 판정) */
    PERFECT_MONTH
}
