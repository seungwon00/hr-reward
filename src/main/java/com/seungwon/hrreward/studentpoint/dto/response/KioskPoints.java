package com.seungwon.hrreward.studentpoint.dto.response;

/**
 * 태블릿 결과 화면의 포인트: 이번에 받은 포인트(없으면 0), 총 포인트, 다음 적립까지 (규칙이 없으면 null),
 * 다음 목표 교환 상품 (켜진 상품이 없으면 null — 그때 화면은 nextReward로 안내)
 */
public record KioskPoints(int earned, int balance, NextReward nextReward, NextItem nextItem) {

    // iconKey: 포인트 규칙의 아이콘 (null이면 기본 별 아이콘). points: 그 규칙으로 다음에 받는 포인트
    public record NextReward(String ruleName, String iconKey, int remaining, int points) {
    }
}
