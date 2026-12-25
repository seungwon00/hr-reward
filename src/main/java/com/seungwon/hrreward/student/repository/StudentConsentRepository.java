package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.StudentConsent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface StudentConsentRepository extends JpaRepository<StudentConsent, Long> {

    List<StudentConsent> findByStudentIdOrderByOccurredAtAscIdAsc(Long studentId);

    // 보호자 피드: 한 학생의 철회 기록 (after 뒤, 본인이 앱에서 한 철회 제외, 최근 것부터, (시각, id)가 (before, beforeId)보다 앞)
    @Query("""
            select c from StudentConsent c join fetch c.student
            where c.student.id = :studentId and c.kind = com.seungwon.hrreward.student.domain.ConsentKind.WITHDRAW
              and (c.guardianUser is null or c.guardianUser.id <> :viewerId) and c.occurredAt > :after
              and (c.occurredAt < :before or (c.occurredAt = :before and c.id < :beforeId))
            order by c.occurredAt desc, c.id desc
            """)
    List<StudentConsent> findWithdrawalsBetween(@Param("studentId") Long studentId, @Param("viewerId") Long viewerId,
                                                @Param("after") LocalDateTime after, @Param("before") LocalDateTime before,
                                                @Param("beforeId") Long beforeId, Pageable pageable);

    @Query("""
            select count(c) from StudentConsent c
            where c.student.id = :studentId and c.kind = com.seungwon.hrreward.student.domain.ConsentKind.WITHDRAW
              and (c.guardianUser is null or c.guardianUser.id <> :viewerId) and c.occurredAt > :after
            """)
    long countWithdrawalsAfter(@Param("studentId") Long studentId, @Param("viewerId") Long viewerId,
                               @Param("after") LocalDateTime after);

    // 학생 파기 배치: 한 학생의 동의·철회 기록 전부 (철회였다면 익명 기록을 먼저 남긴다)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from StudentConsent x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
