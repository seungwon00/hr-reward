package com.seungwon.hrreward.attendance.repository;

import com.seungwon.hrreward.attendance.domain.AttendanceCorrectionRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AttendanceCorrectionRequestRepository extends JpaRepository<AttendanceCorrectionRequest, Long> {

    // 이 매장 요청의 주인. 엔티티를 읽지 않아서, 직원 행을 잠근 뒤 요청을 최신 상태로 읽을 수 있다
    @Query("select q.member.id from AttendanceCorrectionRequest q where q.id = :id and q.store.id = :storeId")
    Optional<Long> findMemberId(@Param("id") Long id, @Param("storeId") Long storeId);

    @Query("""
            select q from AttendanceCorrectionRequest q join fetch q.member m join fetch m.user
              left join fetch q.record left join fetch q.schedule
            where q.id = :id and q.store.id = :storeId
            """)
    Optional<AttendanceCorrectionRequest> findWithMember(@Param("id") Long id, @Param("storeId") Long storeId);

    @Query("""
            select count(q) > 0 from AttendanceCorrectionRequest q
            where q.record.id = :recordId and q.status = com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus.PENDING
            """)
    boolean existsPendingByRecordId(@Param("recordId") Long recordId);

    @Query("""
            select count(q) > 0 from AttendanceCorrectionRequest q
            where q.schedule.id = :scheduleId and q.type = com.seungwon.hrreward.attendance.domain.CorrectionRequestType.ADD
              and q.status = com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus.PENDING
            """)
    boolean existsPendingAddByScheduleId(@Param("scheduleId") Long scheduleId);

    // 같은 직원의 다른 대기 요청 중 요청 구간 [in, out)이 겹치는 것
    @Query("""
            select count(q) > 0 from AttendanceCorrectionRequest q
            where q.member.id = :memberId and (:excludeId is null or q.id <> :excludeId)
              and q.status = com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus.PENDING
              and q.requestedClockInAt < :clockOutAt and q.requestedClockOutAt > :clockInAt
            """)
    boolean existsPendingOverlap(@Param("memberId") Long memberId, @Param("excludeId") Long excludeId,
                                 @Param("clockInAt") LocalDateTime clockInAt,
                                 @Param("clockOutAt") LocalDateTime clockOutAt);

    /**
     * 근무 목록에 붙일 대기 요청: 기록 수정 요청 + 일정에 연결한 추가 요청. 기록·일정 수와 관계없이 한 번에 읽는다.
     * 빈 목록이면 IN ()이 되지 않게 호출하는 쪽이 존재하지 않는 id(0)를 넣는다
     */
    @Query("""
            select q from AttendanceCorrectionRequest q
            where q.status = com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus.PENDING
              and (q.record.id in :recordIds or q.schedule.id in :scheduleIds)
            """)
    List<AttendanceCorrectionRequest> findPendingByRecordOrSchedule(@Param("recordIds") Collection<Long> recordIds,
                                                                    @Param("scheduleIds") Collection<Long> scheduleIds);

    // 마감 차단: 원래 귀속일이나 새 귀속일이 기간에 들어가는 대기 요청 수 (두 달에 걸친 요청은 두 달 모두에서 센다)
    @Query("""
            select count(q) from AttendanceCorrectionRequest q
            where q.store.id = :storeId
              and q.status = com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus.PENDING
              and ((q.attributedDate between :from and :to) or (q.originalAttributedDate between :from and :to))
            """)
    long countPendingInPeriod(@Param("storeId") Long storeId, @Param("from") LocalDate from,
                              @Param("to") LocalDate to);

    // 관리자 승인 목록: 매장의 대기 요청 전체, 오래된 순
    @Query("""
            select q from AttendanceCorrectionRequest q join fetch q.member m join fetch m.user
              left join fetch q.record left join fetch q.schedule
            where q.store.id = :storeId
              and q.status = com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus.PENDING
            order by q.requestedAt, q.id
            """)
    List<AttendanceCorrectionRequest> findPendingByStore(@Param("storeId") Long storeId);

    // 내 요청: 원래 귀속일이나 새 귀속일이 기간에 들어가는 것, 최신순
    @Query("""
            select q from AttendanceCorrectionRequest q join fetch q.member m join fetch m.user u
              left join fetch q.record left join fetch q.schedule
            where q.store.id = :storeId and u.id = :userId
              and ((q.attributedDate between :from and :to) or (q.originalAttributedDate between :from and :to))
            order by q.requestedAt desc, q.id desc
            """)
    List<AttendanceCorrectionRequest> findOfUser(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                                 @Param("from") LocalDate from, @Param("to") LocalDate to);

    // 일정 삭제 전 확인: 요청이 가리키는 일정 (FK)
    boolean existsByScheduleId(Long scheduleId);

    @Query("select q.schedule.id from AttendanceCorrectionRequest q where q.schedule.id in :scheduleIds")
    List<Long> findLinkedScheduleIds(@Param("scheduleIds") Collection<Long> scheduleIds);
}
