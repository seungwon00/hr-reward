package com.seungwon.hrreward.shiftswap.repository;

import com.seungwon.hrreward.shiftswap.domain.ShiftSwapCancelReason;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapRequest;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus;
import com.seungwon.hrreward.shiftswap.dto.response.TakenSwapResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShiftSwapRequestRepository extends JpaRepository<ShiftSwapRequest, Long> {

    /** 잠글 직원 id만 읽는다 (원래 담당자, 받은 사람). 엔티티를 미리 읽으면 락을 얻은 뒤에도 옛 상태가 보인다 */
    interface LockKeys {
        Long getOriginalMemberId();

        Long getTakerMemberId();
    }

    @Query("""
            select r.originalMember.id as originalMemberId, t.id as takerMemberId
            from ShiftSwapRequest r left join r.takerMember t where r.id = :id and r.store.id = :storeId
            """)
    Optional<LockKeys> findLockKeys(@Param("id") Long id, @Param("storeId") Long storeId);

    Optional<ShiftSwapRequest> findByIdAndStoreId(Long id, Long storeId);

    boolean existsByScheduleIdAndStatus(Long scheduleId, ShiftSwapStatus status);

    // 받을 수 있는 대타 목록: 시작 전 열린 요청
    @Query("""
            select r from ShiftSwapRequest r join fetch r.originalMember m join fetch m.user
            where r.store.id = :storeId and r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.OPEN
              and r.shiftStartAt > :now
            order by r.shiftStartAt, r.id
            """)
    List<ShiftSwapRequest> findOpen(@Param("storeId") Long storeId, @Param("now") LocalDateTime now);

    // 매장 내역 (memberId가 있으면 그 직원이 원래 담당자이거나 받은 사람이거나 올린 사람인 것만)
    @Query("""
            select r from ShiftSwapRequest r join fetch r.originalMember m join fetch m.user
            left join fetch r.takerMember t left join fetch t.user
            where r.store.id = :storeId and r.shiftStartAt >= :from and r.shiftStartAt < :to
              and (:memberId is null or m.id = :memberId or t.id = :memberId or r.requestedBy.id = :userId)
            order by r.shiftStartAt, r.id
            """)
    List<ShiftSwapRequest> findHistory(@Param("storeId") Long storeId, @Param("memberId") Long memberId,
                                       @Param("userId") Long userId,
                                       @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // 근무표 표시용: 일정들의 열린·확정 요청, 최근 것부터
    @Query("""
            select r from ShiftSwapRequest r join fetch r.originalMember m join fetch m.user
            where r.schedule.id in :scheduleIds
              and r.status in (com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.OPEN,
                               com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.TAKEN)
            order by r.id desc
            """)
    List<ShiftSwapRequest> findOpenOrTaken(@Param("scheduleIds") Collection<Long> scheduleIds);

    // 지난주 복사용: 일정들의 확정 요청, 오래된 것부터 (첫 요청의 원래 담당자가 "원래 담당자")
    @Query("""
            select r.schedule.id, r.originalMember.id from ShiftSwapRequest r
            where r.schedule.id in :scheduleIds
              and r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.TAKEN
            order by r.id
            """)
    List<Object[]> findTakenOriginals(@Param("scheduleIds") Collection<Long> scheduleIds);

    // 마감 집계용: 일정들의 확정 요청, 오래된 것부터
    @Query("""
            select new com.seungwon.hrreward.shiftswap.dto.response.TakenSwapResponse(
                r.schedule.id, r.originalMember.id, r.takerMember.id)
            from ShiftSwapRequest r
            where r.schedule.id in :scheduleIds
              and r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.TAKEN
            order by r.id
            """)
    List<TakenSwapResponse> findTaken(@Param("scheduleIds") Collection<Long> scheduleIds);

    // 마감 때: 그 기간의 시작이 지난 열린 요청을 만료로 확정. 만료 시각은 처리 시각이 아니라 근무 시작 시각
    @Modifying(flushAutomatically = true)
    @Query("""
            update ShiftSwapRequest r
            set r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.EXPIRED,
                r.expiredAt = r.shiftStartAt, r.updatedAt = :now
            where r.store.id = :storeId
              and r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.OPEN
              and r.shiftStartAt >= :from and r.shiftStartAt < :to and r.shiftStartAt <= :now
            """)
    int expireOpen(@Param("storeId") Long storeId, @Param("from") LocalDateTime from,
                   @Param("to") LocalDateTime to, @Param("now") LocalDateTime now);

    // 일정 수정·삭제·퇴사로 열린 요청 자동 취소 (취소한 사람 없음)
    @Modifying(flushAutomatically = true)
    @Query("""
            update ShiftSwapRequest r
            set r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.CANCELLED,
                r.cancelledAt = :now, r.cancelReason = :reason, r.updatedAt = :now
            where r.schedule.id in :scheduleIds
              and r.status = com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus.OPEN
            """)
    int cancelOpen(@Param("scheduleIds") Collection<Long> scheduleIds,
                   @Param("reason") ShiftSwapCancelReason reason, @Param("now") LocalDateTime now);

    // 일정 삭제 전: FK(RESTRICT)에 걸리지 않게 요청들의 일정 연결을 끊는다. 시간은 스냅샷으로 남아 있다
    @Modifying(flushAutomatically = true)
    @Query("update ShiftSwapRequest r set r.schedule = null, r.updatedAt = :now where r.schedule.id in :scheduleIds")
    int detachSchedules(@Param("scheduleIds") Collection<Long> scheduleIds, @Param("now") LocalDateTime now);
}
