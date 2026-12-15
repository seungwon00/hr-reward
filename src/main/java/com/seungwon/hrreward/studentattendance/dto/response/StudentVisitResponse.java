package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.StudentSessionPolicy;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.studentattendance.domain.VisitSource;

import java.time.LocalDateTime;

/**
 * 방문 한 건. checkInAt·checkOutAt은 원본, effective*는 판정에 쓰는 시각 (원장 수정 반영)
 *
 * @param missedCheckOut 하원 기록 없음 (등원한 날 23:59까지 하원하지 않음)
 * @param corrected      원장이 시각을 고쳤다
 */
public record StudentVisitResponse(Long visitId, Long studentId, LocalDateTime checkInAt, LocalDateTime checkOutAt,
                                   LocalDateTime effectiveCheckInAt, LocalDateTime effectiveCheckOutAt,
                                   VisitSource source, boolean open, boolean missedCheckOut, boolean corrected,
                                   boolean voided) {

    public static StudentVisitResponse of(StudentVisit visit, LocalDateTime now) {
        return new StudentVisitResponse(visit.getId(), visit.getStudent().getId(), visit.getCheckInAt(),
                visit.getCheckOutAt(), visit.getEffectiveCheckInAt(), visit.getEffectiveCheckOutAt(),
                visit.getSource(), visit.isOpen() && !StudentSessionPolicy.isMissedCheckOut(visit.toSpan(), now),
                !visit.isVoided() && StudentSessionPolicy.isMissedCheckOut(visit.toSpan(), now),
                visit.getCorrectedBy() != null, visit.isVoided());
    }
}
