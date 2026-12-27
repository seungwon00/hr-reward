package com.seungwon.hrreward.studentpoint.dto.response;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 다음 목표 안내: 교환 상품 기준 (태블릿 결과 화면, 보호자 자녀 포인트, 원장 학생 포인트 상세).
 *
 * @param pointsLeft       0이면 지금 바꿀 수 있음
 * @param attendancesLeft  남은 포인트를 켜진 출석 규칙으로 환산한 대략 출석 횟수. 바꿀 수 있거나 환산할 규칙이 없으면 null
 */
public record NextItem(String itemName, String iconKey, int price, int pointsLeft, Integer attendancesLeft) {

    /** 계산에 쓰는 교환 상품 값 (지금 바꿀 수 있는 것만 넘긴다) */
    public record Candidate(Long itemId, String name, String iconKey, int price) {
    }

    /**
     * 바꿀 수 있는 상품이 있으면 그중 가장 비싼 것, 없으면 아직 못 바꾸는 상품 중 가장 싼 것. 상품이 없으면 empty.
     * 출석 환산: 출석 1번에 평균 Σ(규칙 포인트 / 횟수)점이 쌓인다고 보고 올림 (월 마감에 판정하는 개근은 progress에 없다)
     */
    public static Optional<NextItem> pick(int balance, List<Candidate> items, List<RuleProgress> progress) {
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
                    return new NextItem(c.name(), c.iconKey(), c.price(), left, attendancesFor(left, progress));
                });
    }

    private static Integer attendancesFor(int pointsLeft, List<RuleProgress> progress) {
        double perAttendance = progress.stream()
                .filter(p -> p.threshold() > 0)
                .mapToDouble(p -> (double) p.points() / p.threshold())
                .sum();
        if (perAttendance <= 0) {
            return null;
        }
        return (int) Math.ceil(pointsLeft / perAttendance - 1e-9);
    }
}
