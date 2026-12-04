package com.seungwon.hrreward.reward.service;

import com.seungwon.hrreward.closing.service.ClosingRewardChecker;
import com.seungwon.hrreward.reward.domain.RewardCandidateStatus;
import com.seungwon.hrreward.reward.repository.RewardCandidateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.stream.Collectors;

/** closing 도메인 포트의 구현. 저장소만 써서 AttendanceClosingService와 빈 순환 의존이 생기지 않게 한다 */
@Component
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RewardClosingChecker implements ClosingRewardChecker {

    private final RewardCandidateRepository candidateRepository;

    @Override
    public RewardCounts countRewards(Long closingId) {
        Map<RewardCandidateStatus, Integer> counts = candidateRepository.countByStatus(closingId).stream()
                .collect(Collectors.toMap(RewardCandidateRepository.StatusCount::getStatus, c -> c.getCount().intValue()));
        return new RewardCounts(counts.getOrDefault(RewardCandidateStatus.PENDING, 0),
                counts.getOrDefault(RewardCandidateStatus.APPROVED, 0),
                counts.getOrDefault(RewardCandidateStatus.EXCLUDED, 0));
    }
}
