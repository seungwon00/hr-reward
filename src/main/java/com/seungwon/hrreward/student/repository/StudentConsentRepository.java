package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.StudentConsent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface StudentConsentRepository extends JpaRepository<StudentConsent, Long> {

    List<StudentConsent> findByStudentIdOrderByOccurredAtAscIdAsc(Long studentId);

    // 보호자 피드: 자녀들의 철회 기록 (최근 것부터, (시각, id)가 (before, beforeId)보다 앞)
    @Query("""
            select c from StudentConsent c join fetch c.student
            where c.student.id in :studentIds and c.kind = com.seungwon.hrreward.student.domain.ConsentKind.WITHDRAW
              and (c.occurredAt < :before or (c.occurredAt = :before and c.id < :beforeId))
            order by c.occurredAt desc, c.id desc
            """)
    List<StudentConsent> findWithdrawalsBefore(@Param("studentIds") Collection<Long> studentIds,
                                               @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId,
                                               Pageable pageable);

    @Query("""
            select count(c) from StudentConsent c
            where c.student.id = :studentId and c.kind = com.seungwon.hrreward.student.domain.ConsentKind.WITHDRAW
              and c.occurredAt > :after
            """)
    long countWithdrawalsAfter(@Param("studentId") Long studentId, @Param("after") LocalDateTime after);
}
