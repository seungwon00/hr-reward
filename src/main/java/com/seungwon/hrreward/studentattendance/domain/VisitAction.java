package com.seungwon.hrreward.studentattendance.domain;

/** 태블릿에서 PIN을 누른 학생이 할 일: 열린 방문이 없으면 등원, 있으면 하원 */
public enum VisitAction {
    CHECK_IN,
    CHECK_OUT
}
