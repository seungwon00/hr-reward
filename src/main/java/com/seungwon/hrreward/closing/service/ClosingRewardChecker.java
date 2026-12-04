package com.seungwon.hrreward.closing.service;

/**
 * 마감에 걸린 보상 상태를 확인하는 포트. 구현은 reward 도메인에 있다.
 * reward → closing 방향으로만 의존하도록, closing은 reward 클래스를 직접 알지 않고 이 인터페이스만 쓴다.
 */
public interface ClosingRewardChecker {

    /** 상태별 보상 후보 수 (무효 처리된 후보는 세지 않는다) */
    RewardCounts countRewards(Long closingId);

    record RewardCounts(int pending, int approved, int excluded) {

        public static final RewardCounts NONE = new RewardCounts(0, 0, 0);

        /** 보상이 한 건이라도 지급됐으면 그 마감은 취소할 수 없다 (#17) */
        public boolean hasApproved() {
            return approved > 0;
        }
    }
}
