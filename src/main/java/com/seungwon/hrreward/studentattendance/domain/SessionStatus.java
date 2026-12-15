package com.seungwon.hrreward.studentattendance.domain;

/**
 * 학생의 수업 회차 하나의 판정 (StudentSessionPolicy). 저장하지 않고 조회할 때 계산한다
 */
public enum SessionStatus {
    /** 수업 시작 전, 아직 등원 안 함 */
    UPCOMING,
    /** 수업이 시작됐는데 아직 등원 안 함 (끝날 때까지 안 오면 ABSENT) */
    NOT_ARRIVED,
    /** 등원해서 아직 하원 안 함 (수업 전·중) */
    IN_CLASS,
    PRESENT,
    /** 지각 (조퇴도 했으면 earlyLeave 표시가 함께 붙는다) */
    LATE,
    EARLY_LEAVE,
    ABSENT,
    /** 원장 표시: 사유 결석 */
    EXCUSED,
    /** 원장 표시: 출석 인정 */
    PRESENT_OVERRIDE
}
