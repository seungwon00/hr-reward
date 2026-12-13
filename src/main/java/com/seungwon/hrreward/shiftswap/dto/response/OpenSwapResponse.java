package com.seungwon.hrreward.shiftswap.dto.response;

import com.seungwon.hrreward.shiftswap.domain.ShiftSwapRequest;

import java.time.LocalDateTime;

/**
 * 받을 수 있는 대타 목록의 한 건. takeable=false면 blockReason:
 * OWN_SHIFT(내 근무), OVERLAP(그 시간에 내 다른 근무가 있음). 화면 배지는 takeable 건수
 */
public record OpenSwapResponse(Long swapId, Long scheduleId,
                               LocalDateTime shiftStartAt, LocalDateTime shiftEndAt, int shiftBreakMinutes,
                               long workMinutes, Long originalMemberId, String originalMemberName,
                               LocalDateTime requestedAt, boolean takeable, BlockReason blockReason) {

    public enum BlockReason {
        OWN_SHIFT, OVERLAP
    }

    public static OpenSwapResponse of(ShiftSwapRequest request, BlockReason blockReason) {
        return new OpenSwapResponse(request.getId(), request.getSchedule().getId(),
                request.getShiftStartAt(), request.getShiftEndAt(), request.getShiftBreakMinutes(),
                request.shiftWorkMinutes(), request.getOriginalMember().getId(),
                request.getOriginalMember().getUser().getName(), request.getRequestedAt(),
                blockReason == null, blockReason);
    }
}
