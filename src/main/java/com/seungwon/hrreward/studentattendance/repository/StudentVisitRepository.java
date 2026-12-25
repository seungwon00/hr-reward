package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentVisitRepository extends JpaRepository<StudentVisit, Long> {

    @Query("select v.student.id from StudentVisit v where v.id = :id and v.store.id = :storeId")
    Optional<Long> findStudentId(@Param("id") Long id, @Param("storeId") Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from StudentVisit v where v.id = :id and v.store.id = :storeId")
    Optional<StudentVisit> findByIdAndStoreIdForUpdate(@Param("id") Long id, @Param("storeId") Long storeId);

    // 학생의 열린 방문 (등원만 한 상태). 생성 컬럼 유니크로 최대 1개
    @Query("""
            select v from StudentVisit v
            where v.student.id = :studentId and v.checkOutAt is null and v.missedCheckOutAt is null and v.voidedAt is null
            """)
    Optional<StudentVisit> findOpen(@Param("studentId") Long studentId);

    // [from, to) 사이에 등원한 방문 (무효 포함, 화면에서 구분). 판정은 무효를 빼고 쓴다
    @Query("""
            select v from StudentVisit v
            where v.student.id in :studentIds and v.effectiveCheckInAt >= :from and v.effectiveCheckInAt < :to
            order by v.effectiveCheckInAt, v.id
            """)
    List<StudentVisit> findByStudentsBetween(@Param("studentIds") Collection<Long> studentIds,
                                             @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // 보호자 피드: 한 학생의 등원 (무효 제외, after 뒤, 최근 것부터, (시각, id)가 (before, beforeId)보다 앞)
    @Query("""
            select v from StudentVisit v join fetch v.student
            where v.student.id = :studentId and v.voidedAt is null and v.effectiveCheckInAt > :after
              and (v.effectiveCheckInAt < :before or (v.effectiveCheckInAt = :before and v.id < :beforeId))
            order by v.effectiveCheckInAt desc, v.id desc
            """)
    List<StudentVisit> findCheckInsBetween(@Param("studentId") Long studentId, @Param("after") LocalDateTime after,
                                           @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId,
                                           Pageable pageable);

    // 보호자 피드: 한 학생의 하원 (무효·하원 기록 없음 제외, after 뒤, 최근 것부터, (시각, id)가 (before, beforeId)보다 앞)
    @Query("""
            select v from StudentVisit v join fetch v.student
            where v.student.id = :studentId and v.voidedAt is null and v.effectiveCheckOutAt > :after
              and (v.effectiveCheckOutAt < :before or (v.effectiveCheckOutAt = :before and v.id < :beforeId))
            order by v.effectiveCheckOutAt desc, v.id desc
            """)
    List<StudentVisit> findCheckOutsBetween(@Param("studentId") Long studentId, @Param("after") LocalDateTime after,
                                            @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId,
                                            Pageable pageable);

    @Query("""
            select count(v) from StudentVisit v
            where v.student.id = :studentId and v.voidedAt is null and v.effectiveCheckInAt > :after
            """)
    long countCheckInsAfter(@Param("studentId") Long studentId, @Param("after") LocalDateTime after);

    @Query("""
            select count(v) from StudentVisit v
            where v.student.id = :studentId and v.voidedAt is null and v.effectiveCheckOutAt > :after
            """)
    long countCheckOutsAfter(@Param("studentId") Long studentId, @Param("after") LocalDateTime after);

    // 학생 파기 배치: 한 학생의 방문 기록 전부 (무효 처리한 것 포함)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from StudentVisit x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
