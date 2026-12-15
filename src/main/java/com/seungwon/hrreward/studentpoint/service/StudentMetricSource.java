package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;

import java.time.LocalDate;

/**
 * 보상 규칙이 세는 지표 하나 (설계 academy.md 5.6). 숙제 등 새 지표는 StudentRewardMetric 값과 이 구현만 더하면
 * 적립·멱등·취소(StudentPointService)는 그대로 쓴다
 */
public interface StudentMetricSource {

    StudentRewardMetric metric();

    /** [from, to] 동안의 횟수 */
    int count(Long storeId, Long studentId, LocalDate from, LocalDate to);

    /** true면 학생 월 마감에서만 판정한다 (등원·수정 때 다시 세지 않음) */
    default boolean judgedOnClosing() {
        return false;
    }
}
