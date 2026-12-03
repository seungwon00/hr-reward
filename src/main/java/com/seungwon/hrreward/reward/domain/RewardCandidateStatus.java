package com.seungwon.hrreward.reward.domain;

/** PENDING ⇄ EXCLUDED, PENDING → APPROVED(끝), PENDING·EXCLUDED → VOIDED(마감 취소, 끝) */
public enum RewardCandidateStatus {
    PENDING, APPROVED, EXCLUDED, VOIDED
}
