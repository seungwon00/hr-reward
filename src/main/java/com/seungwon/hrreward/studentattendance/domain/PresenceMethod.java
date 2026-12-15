package com.seungwon.hrreward.studentattendance.domain;

/**
 * "실제로 그 자리에 왔나"를 무엇으로 확인했는지 (설계 academy.md 3.4). 태블릿 PIN 또는 원장 확인(수동).
 * 알바 GPS 출근(후속 PR)이 같은 개념을 쓰게 되면 공통 패키지로 옮긴다
 */
public enum PresenceMethod {
    KIOSK_PIN,
    MANUAL
}
