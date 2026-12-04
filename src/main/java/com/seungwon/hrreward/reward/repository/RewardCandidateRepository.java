package com.seungwon.hrreward.reward.repository;

import com.seungwon.hrreward.reward.domain.RewardCandidate;
import com.seungwon.hrreward.reward.domain.RewardCandidateStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RewardCandidateRepository extends JpaRepository<RewardCandidate, Long> {

    Optional<RewardCandidate> findByIdAndStoreId(Long id, Long storeId);

    // 검토 화면: 규칙 순, 직원 순. 판정 근거(summary)와 이름을 함께 읽는다
    @Query("""
            select c from RewardCandidate c join fetch c.member m join fetch m.user join fetch c.summary
              left join fetch c.decidedBy
            where c.closing.id = :closingId and c.status <> com.seungwon.hrreward.reward.domain.RewardCandidateStatus.VOIDED
            order by c.rule.id, m.id
            """)
    List<RewardCandidate> findValidByClosing(@Param("closingId") Long closingId);

    @Query("""
            select c from RewardCandidate c join fetch c.couponTemplate
            where c.closing.id = :closingId and c.status in :statuses
            order by c.id
            """)
    List<RewardCandidate> findByClosingAndStatuses(@Param("closingId") Long closingId,
                                                   @Param("statuses") Collection<RewardCandidateStatus> statuses);

    @Query("""
            select c.status as status, count(c) as count from RewardCandidate c
            where c.closing.id = :closingId
            group by c.status
            """)
    List<StatusCount> countByStatus(@Param("closingId") Long closingId);

    interface StatusCount {
        RewardCandidateStatus getStatus();

        Long getCount();
    }
}
