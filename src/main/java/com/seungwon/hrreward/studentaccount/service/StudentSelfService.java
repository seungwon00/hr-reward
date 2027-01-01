package com.seungwon.hrreward.studentaccount.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.guardian.dto.response.ChildAttendanceResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildCouponResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildPointsResponse;
import com.seungwon.hrreward.guardian.service.GuardianChildService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentaccount.dto.response.StudentMeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 학생 본인이 보는 자기 정보 (설계 academy.md 6.6). 본문은 보호자가 보는 자녀 정보와 같다 ({@link GuardianChildService}).
 * 볼 수 있는 기준도 보호자와 같다: 수강 중이거나 퇴원 뒤 보관 기간 안. 동의 철회·보관 기간 지남·계정 연결 해제는 404(E001).
 * 생년월일·보호자·다른 학생 정보는 내려 주지 않는다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentSelfService {

    private final StudentService studentService;
    private final GuardianChildService childService;
    private final Clock clock;

    public StudentMeResponse getMe(Long userId) {
        Student student = requireViewable(userId);
        return StudentMeResponse.of(student, childService.todayOf(student));
    }

    /** @param month 비우면 이번 달 */
    public ChildAttendanceResponse getAttendance(Long userId, YearMonth month) {
        return childService.attendanceOf(requireViewable(userId), month);
    }

    public ChildPointsResponse getPoints(Long userId) {
        return childService.pointsOf(requireViewable(userId));
    }

    public List<ChildCouponResponse> getCoupons(Long userId) {
        return childService.couponsOf(requireViewable(userId));
    }

    private Student requireViewable(Long userId) {
        return studentService.findByAccountUser(userId)
                .filter(student -> student.isViewableOn(LocalDate.now(clock)))
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_NOT_FOUND));
    }
}
