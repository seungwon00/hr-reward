package com.seungwon.hrreward.studentattendance.domain;

import java.time.LocalDate;

/**
 * 학생 출석이 바뀌었다 (태블릿 등원·하원, 방문 추가·수정·무효, 사유 결석·출석 인정). 같은 트랜잭션에서 동기로 처리된다:
 * 포인트가 출석 횟수에 맞춰 적립·취소한다. 학생 행은 이미 잠겨 있다
 *
 * @param date    바뀐 출석의 날짜 (그 날짜가 속한 기간을 다시 센다)
 * @param visitId 태블릿 등원·하원이면 그 방문 (적립 출처), 그 밖에는 null
 */
public record StudentAttendanceChangedEvent(Long storeId, Long studentId, LocalDate date, Long visitId) {
}
