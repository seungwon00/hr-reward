package com.seungwon.hrreward.studentattendance.domain;

/** 오늘 출석 보드의 "지금 상태": 수업 판정과 별개로 그날 방문만 본다 */
public enum PresenceState {
    /** 등원해서 아직 하원하지 않음 */
    IN_ACADEMY,
    /** 그날 방문이 있고 모두 끝남 (하원 기록 없이 닫힌 방문 포함) */
    LEFT,
    /** 그날 방문 없음 */
    NOT_YET
}
