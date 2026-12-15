package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceChangedEvent;
import com.seungwon.hrreward.studentattendance.domain.StudentMonthClosedEvent;
import com.seungwon.hrreward.studentattendance.domain.StudentMonthClosingCancelledEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 학생 출석 → 포인트. 출석 쪽이 포인트를 모르게 이벤트로 잇는다.
 * 동기 리스너라 출석 변경과 같은 트랜잭션에서 적립·취소된다 (적립이 실패하면 출석 변경도 되돌아간다)
 */
@Component
@RequiredArgsConstructor
public class StudentPointEventListener {

    private final StudentPointService pointService;

    @EventListener
    public void onAttendanceChanged(StudentAttendanceChangedEvent event) {
        pointService.reconcileAttendance(event.storeId(), event.studentId(), event.date(), event.visitId());
    }

    @EventListener
    public void onMonthClosed(StudentMonthClosedEvent event) {
        pointService.awardOnClosing(event.storeId(), event.closingId(), event.month(), event.perfectStudentIds());
    }

    @EventListener
    public void onMonthClosingCancelled(StudentMonthClosingCancelledEvent event) {
        pointService.reverseClosing(event.storeId(), event.closingId());
    }
}
