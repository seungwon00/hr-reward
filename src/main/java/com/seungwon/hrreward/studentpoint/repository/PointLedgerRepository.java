package com.seungwon.hrreward.studentpoint.repository;

import com.seungwon.hrreward.studentpoint.domain.LedgerRefType;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PointLedgerRepository extends JpaRepository<PointLedgerEntry, Long> {

    // 한 규칙·기간의 적립 행 (취소된 것 포함, 몇 번째 순)
    @Query("""
            select l from PointLedgerEntry l
            where l.student.id = :studentId and l.rule.id = :ruleId and l.periodKey = :periodKey
              and l.type = com.seungwon.hrreward.studentpoint.domain.LedgerType.EARN_RULE
            order by l.awardSeq, l.id
            """)
    List<PointLedgerEntry> findAwards(@Param("studentId") Long studentId, @Param("ruleId") Long ruleId,
                                      @Param("periodKey") String periodKey);

    // 이 학생의 되돌린 행 id
    @Query("""
            select l.refId from PointLedgerEntry l
            where l.student.id = :studentId and l.type = com.seungwon.hrreward.studentpoint.domain.LedgerType.REVERSAL
            """)
    List<Long> findReversedIds(@Param("studentId") Long studentId);

    // 출처별 적립 (마감 취소 때 그 마감의 개근 적립)
    @Query("""
            select l from PointLedgerEntry l
            where l.storeId = :storeId and l.refType = :refType and l.refId = :refId
              and l.type = com.seungwon.hrreward.studentpoint.domain.LedgerType.EARN_RULE
            order by l.id
            """)
    List<PointLedgerEntry> findAwardsByRef(@Param("storeId") Long storeId, @Param("refType") LedgerRefType refType,
                                           @Param("refId") Long refId);

    Optional<PointLedgerEntry> findByIdAndStudentId(Long id, Long studentId);

    @Query("""
            select l from PointLedgerEntry l left join fetch l.rule
            where l.student.id = :studentId
            order by l.id desc
            """)
    List<PointLedgerEntry> findRecent(@Param("studentId") Long studentId, Pageable pageable);

    // 보호자 피드: 한 학생의 포인트 내역 (after 뒤, 최근 것부터, (시각, id)가 (before, beforeId)보다 앞)
    @Query("""
            select l from PointLedgerEntry l join fetch l.student
            where l.student.id = :studentId and l.createdAt > :after
              and (l.createdAt < :before or (l.createdAt = :before and l.id < :beforeId))
            order by l.createdAt desc, l.id desc
            """)
    List<PointLedgerEntry> findByStudentBetween(@Param("studentId") Long studentId, @Param("after") LocalDateTime after,
                                                @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId,
                                                Pageable pageable);

    long countByStudentIdAndCreatedAtAfter(Long studentId, LocalDateTime after);

    // 학생 파기 배치: 한 학생의 포인트 원장 전부
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PointLedgerEntry x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
