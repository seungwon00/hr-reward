package com.seungwon.hrreward.user.domain;

// 학생 계정을 만든 주체. GUARDIAN = 보호자가 만듦(만 14세 미만, 보호자가 관리), SELF = 학생 본인이 학원 코드로 만듦(만 14세 이상)
public enum ChildOrigin {
    GUARDIAN, SELF
}
