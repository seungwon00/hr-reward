package com.seungwon.hrreward.student.domain;

/**
 * 학생이 더는 수강 중이 아니다 (퇴원·보호자 동의 철회). 보호자 쪽은 쓰지 않은 연결 코드를 폐기한다.
 * 같은 트랜잭션 안에서 바로 처리된다 (@EventListener)
 */
public record StudentDeactivatedEvent(Long studentId) {
}
