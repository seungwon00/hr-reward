package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.student.domain.StudentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 보호자의 자녀 목록 한 줄. 생년월일·만 나이·소속 반은 넣지 않는다 (최소 제공).
 * 동의를 철회한 자녀는 상태와 파기 예정일만 (포인트·오늘은 null, 상세 API는 404)
 * @param purgeAfter 동의 철회한 자녀의 파기 예정일. 그 밖에는 null
 * @param today 수강 중인 자녀의 오늘 등원·하원. 그 밖에는 null
 * @param unreadCount 피드에서 안 읽은 일
 */
public record GuardianChildResponse(Long studentId, String name, Long storeId, String academyName,
                                    StudentStatus status, LocalDate purgeAfter, Integer pointBalance, Today today,
                                    long unreadCount) {

    /**
     * @param checkInAt 오늘 마지막 등원. 없으면 null
     * @param checkOutAt 그 방문의 하원. 아직이면 null
     * @param inAcademy 지금 학원 안에 있나
     */
    public record Today(LocalDateTime checkInAt, LocalDateTime checkOutAt, boolean inAcademy) {
    }
}
