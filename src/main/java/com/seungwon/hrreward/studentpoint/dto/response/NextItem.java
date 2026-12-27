package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.studentpoint.domain.RulePeriod;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 다음 목표 안내: 교환 상품 기준 (태블릿 결과 화면, 보호자 자녀 포인트, 원장 학생 포인트 상세).
 *
 * @param pointsLeft       0이면 지금 바꿀 수 있음
 * @param attendancesLeft  켜진 출석 규칙으로 셈해 본, 남은 포인트에 닿는 출석 횟수. 바꿀 수 있거나 환산 못 하면 null
 *                         (규칙 없음, "달마다 새로"만 있고 이번 달 안에 못 닿음, 50번 넘게 걸림)
 */
public record NextItem(String itemName, String iconKey, int price, int pointsLeft, Integer attendancesLeft) {

    /** 계산에 쓰는 교환 상품 값 (지금 바꿀 수 있는 것만 넘긴다) */
    public record Candidate(Long itemId, String name, String iconKey, int price) {
    }

    /** 출석을 이만큼 늘려 봐도 닿지 않으면 환산하지 않는다 (점수만 보인다) */
    static final int MAX_ATTENDANCES = 50;

    /**
     * 바꿀 수 있는 상품이 있으면 그중 가장 비싼 것, 없으면 아직 못 바꾸는 상품 중 가장 싼 것. 상품이 없으면 empty.
     *
     * @param progress        등원 때 세는 규칙들의 지금 횟수 (월 마감에 판정하는 개근은 들어 있지 않다)
     * @param monthDaysLeft   이번 달에 더 출석할 수 있는 날 수 (오늘 뒤 남은 날). "달마다 새로" 규칙은 그만큼만 센다
     */
    public static Optional<NextItem> pick(int balance, List<Candidate> items, List<RuleProgress> progress,
                                          int monthDaysLeft) {
        Comparator<Candidate> byPrice = Comparator.comparingInt(Candidate::price);
        Comparator<Candidate> byId = Comparator.comparing(Candidate::itemId);
        Optional<Candidate> affordable = items.stream()
                .filter(i -> i.price() <= balance)
                .min(byPrice.reversed().thenComparing(byId));
        if (affordable.isPresent()) {
            Candidate c = affordable.get();
            return Optional.of(new NextItem(c.name(), c.iconKey(), c.price(), 0, null));
        }
        return items.stream()
                .min(byPrice.thenComparing(byId))
                .map(c -> {
                    int left = c.price() - balance;
                    return new NextItem(c.name(), c.iconKey(), c.price(), left,
                            attendancesFor(left, progress, monthDaysLeft));
                });
    }

    /**
     * 출석을 1번씩 늘리며 각 규칙이 주는 포인트를 더해, 남은 포인트에 처음 닿는 출석 횟수.
     * 규칙은 (지금 횟수 + n)이 횟수의 배수가 될 때 준다 (지금 횟수: 달마다 새로 = 이번 달, 계속 누적 = 전체).
     * "달마다 새로" 규칙은 이번 달 남은 날 안의 출석에서만 센다 (다음 달엔 처음부터라 이어 세지 않는다).
     * 50번 안에 닿지 않으면 null (점수만 보인다)
     */
    static Integer attendancesFor(int pointsLeft, List<RuleProgress> progress, int monthDaysLeft) {
        int earned = 0;
        for (int n = 1; n <= MAX_ATTENDANCES; n++) {
            for (RuleProgress rule : progress) {
                boolean counts = rule.period() == RulePeriod.ALL || n <= monthDaysLeft;
                if (counts && rule.threshold() > 0 && (rule.count() + n) % rule.threshold() == 0) {
                    earned += rule.points();
                }
            }
            if (earned >= pointsLeft) {
                return n;
            }
        }
        return null;
    }
}
