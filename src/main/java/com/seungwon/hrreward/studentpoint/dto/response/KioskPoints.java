package com.seungwon.hrreward.studentpoint.dto.response;

/**
 * 태블릿 결과 화면의 포인트: 이번에 받은 포인트(없으면 0), 총 포인트, 다음 보상까지 (규칙이 없으면 null)
 */
public record KioskPoints(int earned, int balance, NextReward nextReward) {

    // iconKey: 보상 규칙의 아이콘 (null이면 기본 별 아이콘)
    public record NextReward(String ruleName, String iconKey, int remaining) {
    }
}
