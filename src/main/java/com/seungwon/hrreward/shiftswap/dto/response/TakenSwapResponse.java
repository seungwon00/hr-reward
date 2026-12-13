package com.seungwon.hrreward.shiftswap.dto.response;

/** 확정(TAKEN)된 대타 1건: 어느 일정을 누가(원래 담당자) 누구에게(받은 사람) 넘겼는지. 마감 집계의 입력 */
public record TakenSwapResponse(Long scheduleId, Long originalMemberId, Long takerMemberId) {
}
