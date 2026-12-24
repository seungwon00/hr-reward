package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.student.domain.ConsentMethod;
import com.seungwon.hrreward.studentpoint.domain.LedgerType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 보호자 앱 안 알림: 자녀의 등원·하원·포인트·동의 철회 (최근 것부터). 별도 테이블 없이 방문·포인트·동의 기록에서 만든다
 * @param unreadCount 모든 자녀의 안 읽은 일 (연결별 마지막으로 본 시각 뒤)
 * @param nextBefore 다음 쪽을 받을 때 before로 보낼 값. 더 없으면 null
 */
public record GuardianFeedResponse(List<Item> items, long unreadCount, LocalDateTime nextBefore) {

    public enum Type {
        CHECK_IN,
        CHECK_OUT,
        POINTS,
        CONSENT_WITHDRAWN
    }

    /**
     * @param amount·ledgerType·memo 포인트일 때만
     * @param consentMethod 동의 철회일 때만: 보호자 앱(APP) / 학원에 서면으로(PAPER). 누가 했는지는 넣지 않는다
     */
    public record Item(Type type, Long studentId, String studentName, LocalDateTime occurredAt, Integer amount,
                       LedgerType ledgerType, String memo, ConsentMethod consentMethod, boolean unread) {
    }
}
