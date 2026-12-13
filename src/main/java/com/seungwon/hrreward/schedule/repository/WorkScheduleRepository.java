package com.seungwon.hrreward.schedule.repository;

import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WorkScheduleRepository extends JpaRepository<WorkSchedule, Long> {

    Optional<WorkSchedule> findByIdAndStoreId(Long id, Long storeId);

    // 잠글 담당자 id만 읽는다. 엔티티를 미리 읽으면 영속성 컨텍스트에 남아 락을 얻은 뒤에도 옛 담당자가 보인다
    @Query("select s.member.id from WorkSchedule s where s.id = :id and s.store.id = :storeId")
    Optional<Long> findMemberId(@Param("id") Long id, @Param("storeId") Long storeId);

    // 근무표: 시작 시각이 [from, to) 인 매장 일정 (근무는 시작한 날에 속한다)
    @Query("""
            select s from WorkSchedule s join fetch s.member m join fetch m.user
            where s.store.id = :storeId and s.startAt >= :from and s.startAt < :to
            order by s.startAt, m.id
            """)
    List<WorkSchedule> findByStoreWithMember(@Param("storeId") Long storeId,
                                             @Param("from") LocalDateTime from,
                                             @Param("to") LocalDateTime to);

    @Query("""
            select s from WorkSchedule s join fetch s.member m join fetch m.user u
            where s.store.id = :storeId and u.id = :userId and s.startAt >= :from and s.startAt < :to
            order by s.startAt
            """)
    List<WorkSchedule> findByStoreAndUser(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                          @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select distinct s.member.id from WorkSchedule s
            where s.store.id = :storeId and s.startAt >= :from and s.startAt < :to
            """)
    List<Long> findMemberIds(@Param("storeId") Long storeId,
                             @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("select s.id from WorkSchedule s where s.store.id = :storeId and s.startAt >= :from and s.startAt < :to")
    List<Long> findIds(@Param("storeId") Long storeId,
                       @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // 같은 직원의 다른 근무와 [startAt, endAt) 구간이 겹치는지. 맞닿는 것(09-13, 13-18)은 겹침이 아니다
    @Query("""
            select count(s) > 0 from WorkSchedule s
            where s.member.id = :memberId and (:excludeId is null or s.id <> :excludeId)
              and s.startAt < :endAt and s.endAt > :startAt
            """)
    boolean existsOverlap(@Param("memberId") Long memberId, @Param("excludeId") Long excludeId,
                          @Param("startAt") LocalDateTime startAt, @Param("endAt") LocalDateTime endAt);

    @Query("""
            select s from WorkSchedule s join fetch s.member m join fetch m.user
            where s.store.id = :storeId and (:memberId is null or m.id = :memberId)
              and s.startAt >= :from and s.startAt < :to
            order by s.startAt, m.id
            """)
    List<WorkSchedule> findByStoreAndMember(@Param("storeId") Long storeId, @Param("memberId") Long memberId,
                                            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // 출근 연결 후보: startAt - 60분 <= now < endAt  ⇔  startAt <= now + 60분 and endAt > now
    @Query("""
            select s from WorkSchedule s
            where s.member.id = :memberId and s.startAt <= :latestStart and s.endAt > :now
            order by s.startAt
            """)
    List<WorkSchedule> findClockInCandidates(@Param("memberId") Long memberId,
                                             @Param("latestStart") LocalDateTime latestStart,
                                             @Param("now") LocalDateTime now);

    // 아직 시작하지 않은 일정 (퇴사 시 삭제 대상 후보)
    @Query("select s.id from WorkSchedule s where s.member.id = :memberId and s.startAt > :now")
    List<Long> findNotStartedIds(@Param("memberId") Long memberId, @Param("now") LocalDateTime now);

    // 퇴사자의 일정만 지운다: 조회한 뒤 담당자가 바뀐 일정(대타 확정 등)은 id가 있어도 지우지 않는다.
    // clearAutomatically는 쓰지 않는다: 퇴사 처리 트랜잭션의 StoreMember까지 분리되어 응답 변환 중 지연 로딩이 실패한다
    @Modifying(flushAutomatically = true)
    @Query("delete from WorkSchedule s where s.id in :ids and s.member.id = :memberId")
    int deleteOfMember(@Param("ids") Collection<Long> ids, @Param("memberId") Long memberId);
}
