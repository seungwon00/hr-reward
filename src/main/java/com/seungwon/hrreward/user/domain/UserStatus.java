package com.seungwon.hrreward.user.domain;

// SUSPENDED: 정지된 학생 계정 (로그인·API 불가, 해제하면 ACTIVE)
public enum UserStatus {
    ACTIVE, SUSPENDED, WITHDRAWN
}
