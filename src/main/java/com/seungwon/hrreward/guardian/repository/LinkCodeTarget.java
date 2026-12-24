package com.seungwon.hrreward.guardian.repository;

// 연결 코드가 가리키는 학생 (잠그기 전에 학생 행부터 잠그려고 id만 먼저 읽는다)
public record LinkCodeTarget(Long codeId, Long studentId, Long storeId) {
}
