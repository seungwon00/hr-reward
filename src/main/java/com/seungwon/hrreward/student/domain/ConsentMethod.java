package com.seungwon.hrreward.student.domain;

// PAPER: 원장·실장이 서면 동의 수령을 기록. APP: 학부모가 앱에서 동의.
// APP_SELF: 만 14세 이상 학생이 자기 학생 계정에 동의 (학원 동의서가 아니라 계정 동의 — 학원 동의 판단에서는 빼고 본다)
public enum ConsentMethod {
    PAPER,
    APP,
    APP_SELF
}
