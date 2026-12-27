package com.seungwon.hrreward.studentpoint.dto;

import com.seungwon.hrreward.studentpoint.domain.RulePeriod;
import com.seungwon.hrreward.studentpoint.dto.response.NextItem;
import com.seungwon.hrreward.studentpoint.dto.response.NextItem.Candidate;
import com.seungwon.hrreward.studentpoint.dto.response.RuleProgress;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 다음 목표 안내 계산: 바꿀 수 있으면 그중 가장 비싼 것, 아니면 가장 가까운(싼) 상품 + 출석 환산 대략값
class NextItemTest {

    private static final Candidate SNACK = new Candidate(1L, "간식 1개", "SNACK", 20);
    private static final Candidate CHICKEN = new Candidate(2L, "치킨", null, 300);
    // 출석 3번마다 10점 + 10번마다 100점 → 출석 1번에 약 13.3점
    private static final List<RuleProgress> RULES = List.of(
            new RuleProgress(1L, "간식", null, 3, RulePeriod.MONTH, 10, 1, 2),
            new RuleProgress(2L, "치킨", null, 10, RulePeriod.MONTH, 100, 1, 9));

    @Test
    void affordableItemsPickTheMostExpensiveOne() {
        NextItem next = NextItem.pick(320, List.of(SNACK, CHICKEN), RULES).orElseThrow();

        assertThat(next.itemName()).isEqualTo("치킨");
        assertThat(next.pointsLeft()).isZero();
        assertThat(next.attendancesLeft()).isNull();
    }

    @Test
    void otherwiseTheCheapestItemNotYetAffordableWithAttendanceEstimate() {
        NextItem next = NextItem.pick(10, List.of(CHICKEN, SNACK), RULES).orElseThrow();

        assertThat(next.itemName()).isEqualTo("간식 1개");
        assertThat(next.iconKey()).isEqualTo("SNACK");
        assertThat(next.price()).isEqualTo(20);
        assertThat(next.pointsLeft()).isEqualTo(10);
        assertThat(next.attendancesLeft()).isEqualTo(1);
    }

    @Test
    void exactEstimateIsNotRoundedUpByFloatingError() {
        List<RuleProgress> tenPerDay = List.of(new RuleProgress(1L, "출석", null, 1, RulePeriod.MONTH, 10, 0, 1));

        assertThat(NextItem.pick(10, List.of(new Candidate(1L, "간식", null, 30)), tenPerDay).orElseThrow()
                .attendancesLeft()).isEqualTo(2);
    }

    @Test
    void noItemsMeansNoGuide() {
        assertThat(NextItem.pick(10, List.of(), RULES)).isEmpty();
    }

    @Test
    void withoutAttendanceRulesOnlyPointsAreGiven() {
        NextItem next = NextItem.pick(0, List.of(SNACK), List.of()).orElseThrow();

        assertThat(next.pointsLeft()).isEqualTo(20);
        assertThat(next.attendancesLeft()).isNull();
    }

    @Test
    void negativeBalanceCountsFromBelowZero() {
        NextItem next = NextItem.pick(-5, List.of(SNACK), RULES).orElseThrow();

        assertThat(next.pointsLeft()).isEqualTo(25);
        assertThat(next.attendancesLeft()).isEqualTo(2);
    }

    @Test
    void samePriceTiesGoToTheOlderItem() {
        Candidate later = new Candidate(9L, "사탕", null, 20);

        assertThat(NextItem.pick(0, List.of(later, SNACK), RULES).orElseThrow().itemName()).isEqualTo("간식 1개");
        assertThat(NextItem.pick(50, List.of(later, SNACK), RULES).orElseThrow().itemName()).isEqualTo("간식 1개");
    }
}
