package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.studentpoint.domain.LedgerRefType;
import com.seungwon.hrreward.studentpoint.domain.LedgerType;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 포인트 내역 한 줄. reversed = 나중에 되돌려진 행 (화면에서 줄을 그어 보여 준다)
 */
public record LedgerEntryResponse(Long entryId, int amount, LedgerType type, String memo, String periodKey,
                                  LedgerRefType refType, Long refId, boolean reversed, LocalDateTime createdAt) {

    public static LedgerEntryResponse of(PointLedgerEntry e, Set<Long> reversedIds) {
        return new LedgerEntryResponse(e.getId(), e.getAmount(), e.getType(), e.getMemo(), e.getPeriodKey(),
                e.getRefType(), e.getRefId(), reversedIds.contains(e.getId()), e.getCreatedAt());
    }
}
