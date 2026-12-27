package com.seungwon.hrreward.studentpoint.dto;

import com.seungwon.hrreward.studentpoint.domain.RulePeriod;
import com.seungwon.hrreward.studentpoint.dto.response.NextItem;
import com.seungwon.hrreward.studentpoint.dto.response.NextItem.Candidate;
import com.seungwon.hrreward.studentpoint.dto.response.RuleProgress;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 다음 목표 안내 계산: 바꿀 수 있으면 그중 가장 비싼 것, 아니면 가장 가까운(싼) 상품.
// 출석 환산은 평균이 아니라 출석을 1번씩 늘려 보며 규칙이 실제로 주는 포인트를 더한다
class NextItemTest {

    /** 이번 달 남은 날이 넉넉할 때 */
    private static final int MONTH = 25;
    private static final Candidate SNACK = new Candidate(1L, "간식 1개", "SNACK", 20);
    private static final Candidate CHICKEN = new Candidate(2L, "치킨", null, 300);

    private static RuleProgress every(int threshold, int points, RulePeriod period, int count) {
        return new RuleProgress((long) threshold, "규칙", null, threshold, period, points, count,
                threshold - count % threshold);
    }

    /** 출석 3번마다 +10점, 10번마다 +100점 (둘 다 달마다 새로), 이번 달 지금 count번 */
    private static List<RuleProgress> snackAndChicken(int count) {
        return List.of(every(3, 10, RulePeriod.MONTH, count), every(10, 100, RulePeriod.MONTH, count));
    }

    private static Integer attendances(int balance, Candidate item, List<RuleProgress> rules, int monthDaysLeft) {
        return NextItem.pick(balance, List.of(item), rules, monthDaysLeft).orElseThrow().attendancesLeft();
    }

    @Test
    void bonusRulesDoNotShortenTheCount() {
        // 평균(출석 1번에 약 13.3점)이면 2번이지만, 실제로는 3번째(+10)·6번째(+10) 출석이 필요하다
        assertThat(attendances(0, SNACK, snackAndChicken(0), MONTH)).isEqualTo(6);
    }

    @Test
    void countsFromThisMonthsCurrentCount() {
        // 지금 2번: 3번째(+10, 1번 뒤)·6번째(+10, 4번 뒤)
        assertThat(attendances(0, SNACK, snackAndChicken(2), MONTH)).isEqualTo(4);
    }

    @Test
    void aBigBonusCloseByCountsAtOnce() {
        // 지금 8번, 100점 필요: 9번째(+10), 10번째(+100) → 2번
        assertThat(attendances(0, new Candidate(3L, "피자", null, 100), snackAndChicken(8), MONTH)).isEqualTo(2);
    }

    @Test
    void cumulativeRulesKeepCountingPastTheMonth() {
        // 계속 누적 5번마다 +10점, 지금 3번, 이번 달 남은 날 1일: 5번째(+10)·10번째(+10) → 7번
        List<RuleProgress> rules = List.of(every(5, 10, RulePeriod.ALL, 3));
        assertThat(attendances(0, SNACK, rules, 1)).isEqualTo(7);
    }

    @Test
    void monthlyRulesOnlyCountWithinTheMonth() {
        // 달마다 새로만 있고 이번 달 남은 날 안에 못 닿으면 점수만 (지금 0번, 남은 날 5일이면 3번째 +10까지만)
        assertThat(attendances(0, SNACK, snackAndChicken(0), 5)).isNull();
        // 남은 날 6일이면 닿는다
        assertThat(attendances(0, SNACK, snackAndChicken(0), 6)).isEqualTo(6);
    }

    @Test
    void moreThanFiftyAttendancesMeansNoEstimate() {
        // 출석 1번마다 +1점, 51점 필요
        List<RuleProgress> rules = List.of(every(1, 1, RulePeriod.ALL, 0));
        assertThat(attendances(0, new Candidate(4L, "큰 상품", null, 50), rules, MONTH)).isEqualTo(50);
        assertThat(attendances(0, new Candidate(4L, "큰 상품", null, 51), rules, MONTH)).isNull();
    }

    @Test
    void withoutAttendanceRulesOnlyPointsAreGiven() {
        NextItem next = NextItem.pick(0, List.of(SNACK), List.of(), MONTH).orElseThrow();

        assertThat(next.pointsLeft()).isEqualTo(20);
        assertThat(next.attendancesLeft()).isNull();
    }

    @Test
    void affordableItemsPickTheMostExpensiveOne() {
        NextItem next = NextItem.pick(320, List.of(SNACK, CHICKEN), snackAndChicken(0), MONTH).orElseThrow();

        assertThat(next.itemName()).isEqualTo("치킨");
        assertThat(next.pointsLeft()).isZero();
        assertThat(next.attendancesLeft()).isNull();
    }

    @Test
    void otherwiseTheCheapestItemNotYetAffordable() {
        NextItem next = NextItem.pick(10, List.of(CHICKEN, SNACK), snackAndChicken(0), MONTH).orElseThrow();

        assertThat(next.itemName()).isEqualTo("간식 1개");
        assertThat(next.iconKey()).isEqualTo("SNACK");
        assertThat(next.price()).isEqualTo(20);
        assertThat(next.pointsLeft()).isEqualTo(10);
        assertThat(next.attendancesLeft()).isEqualTo(3);
    }

    @Test
    void noItemsMeansNoGuide() {
        assertThat(NextItem.pick(10, List.of(), snackAndChicken(0), MONTH)).isEmpty();
    }

    @Test
    void negativeBalanceCountsFromBelowZero() {
        NextItem next = NextItem.pick(-5, List.of(SNACK), snackAndChicken(0), MONTH).orElseThrow();

        assertThat(next.pointsLeft()).isEqualTo(25);
        assertThat(next.attendancesLeft()).isEqualTo(9);
    }

    @Test
    void samePriceTiesGoToTheOlderItem() {
        Candidate later = new Candidate(9L, "사탕", null, 20);

        assertThat(NextItem.pick(0, List.of(later, SNACK), List.of(), MONTH).orElseThrow().itemName()).isEqualTo("간식 1개");
        assertThat(NextItem.pick(50, List.of(later, SNACK), List.of(), MONTH).orElseThrow().itemName()).isEqualTo("간식 1개");
    }
}
