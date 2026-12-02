package com.seungwon.hrreward.attendance.repository;

import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    // 퇴근 전(열린) 기록. 호출 전에 직원 행을 잠가 동시 출퇴근을 직렬화한다
    @Query("""
            select r from AttendanceRecord r left join fetch r.schedule
            where r.member.id = :memberId and r.clockOutAt is null and r.missedClockOutAt is null
            """)
    Optional<AttendanceRecord> findOpenByMemberId(@Param("memberId") Long memberId);

    boolean existsByScheduleId(Long scheduleId);

    @Query("select r.schedule.id from AttendanceRecord r where r.schedule.id in :scheduleIds")
    List<Long> findLinkedScheduleIds(@Param("scheduleIds") Collection<Long> scheduleIds);

    @Query("select r from AttendanceRecord r where r.schedule.id in :scheduleIds")
    List<AttendanceRecord> findByScheduleIdIn(@Param("scheduleIds") Collection<Long> scheduleIds);

    // 일정 외 근무: 출근 시각이 [from, to) (memberId가 null이면 매장 전체)
    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user
            where r.store.id = :storeId and r.schedule is null and (:memberId is null or m.id = :memberId)
              and r.clockInAt >= :from and r.clockInAt < :to
            """)
    List<AttendanceRecord> findUnscheduled(@Param("storeId") Long storeId, @Param("memberId") Long memberId,
                                           @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user u
            where r.store.id = :storeId and r.schedule is null and u.id = :userId
              and r.clockInAt >= :from and r.clockInAt < :to
            """)
    List<AttendanceRecord> findUnscheduledOfUser(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                                 @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // 지금 열린 기록 (전날 시작한 야간 근무 포함). userId가 null이면 매장 전체
    @Query("""
            select r from AttendanceRecord r join fetch r.member m join fetch m.user u left join fetch r.schedule
            where r.store.id = :storeId and r.clockOutAt is null and r.missedClockOutAt is null
              and (:userId is null or u.id = :userId)
            """)
    List<AttendanceRecord> findOpenByStore(@Param("storeId") Long storeId, @Param("userId") Long userId);
}
