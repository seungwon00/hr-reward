package com.seungwon.hrreward.store.repository;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StoreMemberRepository extends JpaRepository<StoreMember, Long> {

    Optional<StoreMember> findByStoreIdAndUserId(Long storeId, Long userId);

    Optional<StoreMember> findByIdAndStoreId(Long id, Long storeId);

    List<StoreMember> findAllByIdInAndStoreId(Collection<Long> ids, Long storeId);

    // 근무 일정 등록 시 겹침 검사·퇴사 처리와 직렬화하기 위한 SELECT ... FOR UPDATE
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from StoreMember m where m.id = :id and m.store.id = :storeId")
    Optional<StoreMember> findByIdAndStoreIdForUpdate(@Param("id") Long id, @Param("storeId") Long storeId);

    // 출퇴근 시 본인 직원 행을 잠가 같은 직원의 출근·퇴근·일정 변경을 직렬화한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from StoreMember m where m.store.id = :storeId and m.user.id = :userId")
    Optional<StoreMember> findByStoreIdAndUserIdForUpdate(@Param("storeId") Long storeId, @Param("userId") Long userId);

    // 여러 행을 잠글 때 순서를 고정해 교착을 피한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from StoreMember m where m.id in :ids and m.store.id = :storeId order by m.id")
    List<StoreMember> findAllByIdInAndStoreIdForUpdate(@Param("ids") Collection<Long> ids,
                                                       @Param("storeId") Long storeId);

    @Query("""
            select m.role from StoreMember m
            where m.store.id = :storeId and m.user.id = :userId and m.status = :status
            """)
    Optional<StoreRole> findRole(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                 @Param("status") StoreMemberStatus status);

    // 엔티티를 영속성 컨텍스트에 올리지 않는 id·역할 조회 (뒤에서 같은 행을 잠가 최신 상태로 읽을 때)
    @Query("""
            select m.id as id, m.role as role from StoreMember m
            where m.store.id = :storeId and m.user.id = :userId and m.status = :status
            """)
    Optional<IdAndRole> findIdAndRole(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                      @Param("status") StoreMemberStatus status);

    interface IdAndRole {
        Long getId();

        StoreRole getRole();
    }

    @Query("""
            select m from StoreMember m join fetch m.store s
            where m.user.id = :userId and m.status in :statuses and s.status = :storeStatus
            order by s.name, s.id
            """)
    List<StoreMember> findByUserWithStore(@Param("userId") Long userId,
                                          @Param("statuses") Collection<StoreMemberStatus> statuses,
                                          @Param("storeStatus") StoreStatus storeStatus);

    // 매장·상태별 인원 수 (매장 선택 화면의 승인 대기·직원 수 배지)
    @Query("""
            select m.store.id as storeId, m.status as status, count(m) as count from StoreMember m
            where m.store.id in :storeIds and m.status in :statuses
            group by m.store.id, m.status
            """)
    List<StatusCount> countByStoreAndStatus(@Param("storeIds") Collection<Long> storeIds,
                                            @Param("statuses") Collection<StoreMemberStatus> statuses);

    interface StatusCount {
        Long getStoreId();

        StoreMemberStatus getStatus();

        Long getCount();
    }

    @Query("""
            select m from StoreMember m join fetch m.user
            where m.store.id = :storeId and (:status is null or m.status = :status)
            order by m.id
            """)
    List<StoreMember> findByStoreWithUser(@Param("storeId") Long storeId, @Param("status") StoreMemberStatus status);
}
