package com.seungwon.hrreward.schedule.dto.response;

// skippedCount: 퇴사 등으로 ACTIVE가 아닌 직원(대타로 받은 근무는 원래 담당자)의 일정, 또는 대상 주의 기존 근무와 겹쳐 건너뛴 일정 수
public record ScheduleCopyResponse(int createdCount, int skippedCount) {
}
