package com.seungwon.hrreward.attendance.repository;

import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 조회는 반영된 시각(effective*) 기준이고, 무효 처리된 기록은 뺀다.
 * 예외: 일정에 연결된 기록이 있는지(existsByScheduleId, findLinkedScheduleIds)는 무효 기록도 센다 (일정 FK가 남아 있어서)
 */
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    // 퇴근 전(열린) 기록. 호출 전에 직원 행을 잠가 동시 출퇴근을 직렬화한다
    @Query("""
            select r from AttendanceRecord r left join fetch r.schedule
            where r.member.id = :memberId and r.effectiveClockOutAt is null and r.missedClockOutAt is null
              and r.voidedAt is null
            """)
    Optional<AttendanceRecord> findOpenByMemberId(@Param("memberId") Long memberId);

    boolean existsByScheduleId(Long scheduleId);

    @Query("select r.schedule.id from AttendanceRecord r where r.schedule.id in :scheduleIds")
    List<Long> findLinkedScheduleIds(@Param("scheduleIds") Collection<Long> scheduleIds);

    // 출근 연결용: 유효한 기록이 연결된 일정
    @Query("select r.schedule.id from AttendanceRecord r where r.schedule.id in :scheduleIds and r.voidedAt is null")
    List<Long> findActiveLinkedScheduleIds(@Param("scheduleIds") Collection<Long> scheduleIds);

    @Query("select count(r) > 0 from AttendanceRecord r where r.schedule.id = :scheduleId and r.voidedAt is null")
    boolean existsActiveByScheduleId(@Param("scheduleId") Long scheduleId);

    @Query("select r from AttendanceRecord r where r.schedule.id in :scheduleIds and r.voidedAt is null")
    List<AttendanceRecord> findByScheduleIdIn(@Param("scheduleIds") Collection<Long> scheduleIds);

    // 일정 외 근무: 반영된 출근 시각이 [from, to) (memberId가 null이면 매장 전체)
    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user
            where r.store.id = :storeId and r.schedule is null and (:memberId is null or m.id = :memberId)
              and r.effectiveClockInAt >= :from and r.effectiveClockInAt < :to and r.voidedAt is null
            """)
    List<AttendanceRecord> findUnscheduled(@Param("storeId") Long storeId, @Param("memberId") Long memberId,
                                           @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user u
            where r.store.id = :storeId and r.schedule is null and u.id = :userId
              and r.effectiveClockInAt >= :from and r.effectiveClockInAt < :to and r.voidedAt is null
            """)
    List<AttendanceRecord> findUnscheduledOfUser(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                                 @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // 지금 열린 기록 (전날 시작한 야간 근무 포함). userId가 null이면 매장 전체
    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user u left join fetch r.schedule
            where r.store.id = :storeId and r.effectiveClockOutAt is null and r.missedClockOutAt is null
              and r.voidedAt is null and (:userId is null or u.id = :userId)
            """)
    List<AttendanceRecord> findOpenByStore(@Param("storeId") Long storeId, @Param("userId") Long userId);

    // 이 매장의 유효한 기록의 주인. 엔티티를 읽지 않아서, 직원 행을 잠근 뒤 기록을 최신 상태로 읽을 수 있다
    @Query("""
            select r.member.id from AttendanceRecord r
            where r.id = :id and r.store.id = :storeId and r.voidedAt is null
            """)
    Optional<Long> findActiveMemberId(@Param("id") Long id, @Param("storeId") Long storeId);

    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user left join fetch r.schedule
            where r.id = :id and r.store.id = :storeId
            """)
    Optional<AttendanceRecord> findWithMember(@Param("id") Long id, @Param("storeId") Long storeId);

    // 겹침 검사 후보: 같은 직원의 유효한 기록 중 반영 출근이 [from, to)
    @Query("""
            select r from AttendanceRecord r left join fetch r.schedule
            where r.member.id = :memberId and r.voidedAt is null and (:excludeId is null or r.id <> :excludeId)
              and r.effectiveClockInAt >= :from and r.effectiveClockInAt < :to
            """)
    List<AttendanceRecord> findOverlapCandidates(@Param("memberId") Long memberId, @Param("excludeId") Long excludeId,
                                                 @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
