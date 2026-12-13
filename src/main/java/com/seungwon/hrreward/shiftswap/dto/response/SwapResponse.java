package com.seungwon.hrreward.shiftswap.dto.response;

import com.seungwon.hrreward.shiftswap.domain.ShiftSwapCancelReason;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapRequest;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;

import java.time.LocalDateTime;

/**
 * 대타 요청과 그 이력 (올림·받음·취소·되돌림·만료 각각 누가·언제).
 * status는 시작 시각이 지난 OPEN을 EXPIRED로 보여 준다. scheduleId는 일정이 삭제됐으면 null.
 * cancelledByName이 null이고 cancelledAt이 있으면 자동 취소(cancelReason이 원인)
 */
public record SwapResponse(Long swapId, Long scheduleId,
                           LocalDateTime shiftStartAt, LocalDateTime shiftEndAt, int shiftBreakMinutes,
                           long workMinutes, ShiftSwapStatus status,
                           Long originalMemberId, String originalMemberName,
                           Long takerMemberId, String takerMemberName,
                           String requestedByName, LocalDateTime requestedAt,
                           LocalDateTime takenAt,
                           String cancelledByName, LocalDateTime cancelledAt, ShiftSwapCancelReason cancelReason,
                           String revertedByName, LocalDateTime revertedAt,
                           LocalDateTime expiredAt) {

    public static SwapResponse of(ShiftSwapRequest request, LocalDateTime now) {
        ShiftSwapStatus status = request.effectiveStatus(now);
        return new SwapResponse(request.getId(),
                request.getSchedule() == null ? null : request.getSchedule().getId(),
                request.getShiftStartAt(), request.getShiftEndAt(), request.getShiftBreakMinutes(),
                request.shiftWorkMinutes(), status,
                request.getOriginalMember().getId(), memberName(request.getOriginalMember()),
                request.getTakerMember() == null ? null : request.getTakerMember().getId(),
                memberName(request.getTakerMember()),
                name(request.getRequestedBy()), request.getRequestedAt(),
                request.getTakenAt(),
                name(request.getCancelledBy()), request.getCancelledAt(), request.getCancelReason(),
                name(request.getRevertedBy()), request.getRevertedAt(),
                // DB에 아직 EXPIRED가 기록되지 않았으면 만료 시각은 근무 시작 시각
                status == ShiftSwapStatus.EXPIRED && request.getExpiredAt() == null
                        ? request.getShiftStartAt() : request.getExpiredAt());
    }

    private static String memberName(StoreMember member) {
        return member == null ? null : member.getUser().getName();
    }

    private static String name(User user) {
        return user == null ? null : user.getName();
    }
}
