package com.seungwon.hrreward.store.domain;

/**
 * 직원이 매장을 떠남(LEFT: 관리자 퇴사 처리 또는 본인 나가기).
 * store 도메인은 이 이벤트만 발행하고, 후속 정리(예: 앞으로의 근무 일정 삭제)는 각 도메인이 구독해서 처리한다.
 * 리스너는 발행한 트랜잭션 안에서 동기로 실행되므로 정리에 실패하면 퇴사 처리도 함께 롤백된다.
 */
public record StoreMemberLeftEvent(Long storeId, Long memberId) {
}
