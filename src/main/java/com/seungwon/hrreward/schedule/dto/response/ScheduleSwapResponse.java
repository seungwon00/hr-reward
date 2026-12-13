package com.seungwon.hrreward.schedule.dto.response;

// 근무표·내 근무에 붙는 대타 표시. status: OPEN(대타 구하는 중) / TAKEN(대타로 받은 근무)
public record ScheduleSwapResponse(Long swapId, String status, Long originalMemberId, String originalMemberName) {
}
