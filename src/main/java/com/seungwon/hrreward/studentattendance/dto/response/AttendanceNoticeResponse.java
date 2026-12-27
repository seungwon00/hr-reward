package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.AttendanceNotice;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeStatus;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeType;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 보호자 출석 연락 하나 (보호자·원장·실장·강사가 같은 모양을 본다). 보낸 보호자·처리한 사람은 넣지 않는다
 * @param sentAt 보낸 시각
 * @param closedAt 취소·확인·반려한 시각 (처리 전이면 null)
 */
public record AttendanceNoticeResponse(Long noticeId, Long studentId, String studentName, AttendanceNoticeType type,
                                       LocalDate date, AttendanceNoticeStatus status, LocalDateTime sentAt,
                                       LocalDateTime closedAt) {

    public static AttendanceNoticeResponse from(AttendanceNotice n) {
        LocalDateTime closed = n.getCancelledAt() != null ? n.getCancelledAt() : n.getDecidedAt();
        return new AttendanceNoticeResponse(n.getId(), n.getStudent().getId(), n.getStudent().getName(), n.getType(),
                n.getNoticeDate(), n.getStatus(), n.getCreatedAt(), closed);
    }
}
