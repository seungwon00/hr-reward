package com.seungwon.hrreward.student.domain;

// 학년. 유치부 5·6·7세(학원 관례인 한국식 나이), 초1~6, 중1~3, 고1~3, 그 밖(재수·성인 등). 설계 academy.md 15.1
public enum Grade {
    KINDER_5, KINDER_6, KINDER_7,
    E1, E2, E3, E4, E5, E6,
    M1, M2, M3,
    H1, H2, H3,
    ETC
}
