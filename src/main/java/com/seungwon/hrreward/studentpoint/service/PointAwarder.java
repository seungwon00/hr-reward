package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.studentpoint.domain.LedgerRefType;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardRule;
import com.seungwon.hrreward.studentpoint.repository.PointLedgerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 원장에 행을 넣고 잔액 캐시를 함께 바꾼다. 부르는 쪽이 학생 행을 잠갔다.
 * <p>
 * 규칙 적립은 "받아야 할 적립 수"에 맞춘다(설계 5.4): target = floor(횟수 / N).
 * 살아 있는(되돌리지 않은) 적립이 모자라면 다음 seq부터 적립하고, 많으면 가장 큰 seq부터 되돌린다.
 * 같은 상태에서 몇 번을 불러도 결과가 같다(멱등). award_key 유니크가 마지막 방어선이다
 */
@Component
@RequiredArgsConstructor
public class PointAwarder {

    private final PointLedgerRepository ledgerRepository;

    /** @return 새로 적립한 포인트 합 (되돌린 것은 빼지 않음) */
    public int reconcile(Student student, StudentRewardRule rule, String periodKey, int target,
                         LedgerRefType refType, Long refId) {
        List<PointLedgerEntry> awards = ledgerRepository.findAwards(student.getId(), rule.getId(), periodKey);
        Set<Long> reversed = new HashSet<>(ledgerRepository.findReversedIds(student.getId()));
        List<PointLedgerEntry> alive = awards.stream().filter(a -> !reversed.contains(a.getId())).toList();

        int earned = 0;
        for (int seq = alive.size() + 1; seq <= target; seq++) {
            int finalSeq = seq;
            int attempt = (int) awards.stream().filter(a -> a.getAwardSeq() == finalSeq).count() + 1;
            earned += add(student, PointLedgerEntry.earnRule(student, rule, periodKey, seq, attempt, refType, refId));
        }
        for (int i = alive.size() - 1; i >= target; i--) {
            add(student, alive.get(i).reverse(rule.getName() + " 취소 (출석이 바뀜)", null));
        }
        return earned;
    }

    /** 이 행을 되돌린다 (이미 되돌렸으면 아무것도 하지 않음) */
    public void reverse(Student student, PointLedgerEntry entry, String memo, Long userId) {
        if (!ledgerRepository.findReversedIds(student.getId()).contains(entry.getId())) {
            add(student, entry.reverse(memo, userId));
        }
    }

    public int add(Student student, PointLedgerEntry entry) {
        ledgerRepository.saveAndFlush(entry);
        student.addPoints(entry.getAmount());
        return entry.getAmount();
    }
}
