package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.student.domain.ConsentMethod;
import com.seungwon.hrreward.studentpoint.domain.LedgerType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 보호자 앱 안 알림: 자녀의 등원·하원·포인트·동의 철회 (최근 것부터). 별도 테이블 없이 방문·포인트·동의 기록에서 만든다
 * @param unreadCount 모든 자녀의 안 읽은 일 (연결별 마지막으로 본 시각 뒤)
 * @param nextCursor 다음 쪽을 받을 때 cursor로 보낼 값 (시각·종류·id, 그대로 돌려보내면 된다). 더 없으면 null
 */
public record GuardianFeedResponse(List<Item> items, long unreadCount, String nextCursor) {

    /** 같은 시각이면 뒤에 선언된 종류가 먼저 보인다 (예: 등원과 그 적립 → 적립이 위) */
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
