package com.seungwon.hrreward.studentattendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.studentattendance.repository.StudentAttendanceClosingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 마감된 달의 학생 출석(방문·사유 결석·출석 인정)은 바꿀 수 없다 (E010). 학생 행을 잠근 뒤 부른다:
 * 마감도 학생 행을 잠그므로 둘이 겹치면 한쪽이 기다리고, 잠금 읽기라 먼저 커밋된 마감을 본다
 */
@Component
@RequiredArgsConstructor
public class StudentClosedPeriodChecker {

    private final StudentAttendanceClosingRepository closingRepository;

    public void requireOpen(Long storeId, LocalDate... dates) {
        for (LocalDate date : dates) {
            if (date != null && !closingRepository.findActiveCoveringForShare(storeId, date).isEmpty()) {
                throw new BusinessException(ErrorCode.STUDENT_PERIOD_CLOSED);
            }
        }
    }
}
