package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.studentpoint.domain.LedgerRefType;
import com.seungwon.hrreward.studentpoint.domain.LedgerType;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

/**
 * 포인트 내역 한 줄. reversed = 나중에 되돌려진 행 (화면에서 줄을 그어 보여 준다).
 * cancelReason = 교환 취소(환불) 행일 때 쿠폰을 취소하며 남긴 사유 (없으면 null)
 */
public record LedgerEntryResponse(Long entryId, int amount, LedgerType type, String memo, String periodKey,
                                  LedgerRefType refType, Long refId, boolean reversed, String cancelReason,
                                  LocalDateTime createdAt) {

    /**
     * @param cancelReasons 교환 차감 원장 행 id → 그 교환 쿠폰의 취소 사유. 환불 행은 차감 행을 refId로 가리킨다
     */
    public static LedgerEntryResponse of(PointLedgerEntry e, Set<Long> reversedIds, Map<Long, String> cancelReasons) {
        String cancelReason = e.getType() == LedgerType.REVERSAL && e.getRefType() == LedgerRefType.LEDGER
                ? cancelReasons.get(e.getRefId()) : null;
        return new LedgerEntryResponse(e.getId(), e.getAmount(), e.getType(), e.getMemo(), e.getPeriodKey(),
                e.getRefType(), e.getRefId(), reversedIds.contains(e.getId()), cancelReason, e.getCreatedAt());
    }
}
