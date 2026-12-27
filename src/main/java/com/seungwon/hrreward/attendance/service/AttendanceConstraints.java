package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * 출퇴근 기록 저장 때 DB 제약 위반을 원인에 맞는 에러로 바꾼다 (#37).
 * 직원 행 락으로 막히는 경우라 평소엔 일어나지 않지만, 제약이 마지막 방어선일 때 원인을 숨기지 않게 제약 이름으로 구분한다
 */
final class AttendanceConstraints {

    /** 직원당 열린(퇴근 전) 기록 1개 */
    static final String OPEN_MEMBER = "uk_attendance_records_open_member";
    /** 일정당 유효한 기록 1개 */
    static final String ACTIVE_SCHEDULE = "uk_attendance_records_active_schedule";

    private AttendanceConstraints() {
    }

    /**
     * 열린 기록 UNIQUE → ALREADY_CLOCKED_IN, 일정 연결 UNIQUE → SCHEDULE_ALREADY_HAS_ATTENDANCE.
     * 그 밖(FK 등)은 원래 예외 그대로 돌려준다 (부르는 쪽이 던진다)
     */
    static RuntimeException translate(DataIntegrityViolationException e) {
        String name = constraintName(e);
        if (OPEN_MEMBER.equals(name)) {
            return new BusinessException(ErrorCode.ALREADY_CLOCKED_IN);
        }
        if (ACTIVE_SCHEDULE.equals(name)) {
            return new BusinessException(ErrorCode.SCHEDULE_ALREADY_HAS_ATTENDANCE);
        }
        return e;
    }

    // Hibernate가 뽑은 제약 이름. MySQL은 "테이블.제약" 꼴로 올 수 있어 마지막 부분만, 대소문자 무시
    static String constraintName(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && cve.getConstraintName() != null) {
                String name = cve.getConstraintName();
                return name.substring(name.lastIndexOf('.') + 1).replace("`", "").toLowerCase();
            }
        }
        return null;
    }
}
