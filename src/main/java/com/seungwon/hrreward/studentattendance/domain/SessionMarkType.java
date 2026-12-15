package com.seungwon.hrreward.studentattendance.domain;

/** 원장 처리: 사유 결석(병결 등, 결석·지각·조퇴보다 우선) / 출석 인정(태블릿 고장 등) */
public enum SessionMarkType {
    EXCUSED,
    PRESENT_OVERRIDE
}
