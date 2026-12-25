package com.seungwon.hrreward.student.repository;

/** 파기 배치 대상: 학생 id와 학원 id만 (이름 등은 읽지 않는다) */
public record PurgeTarget(Long studentId, Long storeId) {
}
