package com.seungwon.hrreward.store.repository;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StoreMemberRepository extends JpaRepository<StoreMember, Long> {

    Optional<StoreMember> findByStoreIdAndUserId(Long storeId, Long userId);

    Optional<StoreMember> findByIdAndStoreId(Long id, Long storeId);

    @Query("""
            select m.role from StoreMember m
            where m.store.id = :storeId and m.user.id = :userId and m.status = :status
            """)
    Optional<StoreRole> findRole(@Param("storeId") Long storeId, @Param("userId") Long userId,
                                 @Param("status") StoreMemberStatus status);

    @Query("""
            select m from StoreMember m join fetch m.store s
            where m.user.id = :userId and m.status in :statuses and s.status = :storeStatus
            order by s.name, s.id
            """)
    List<StoreMember> findByUserWithStore(@Param("userId") Long userId,
                                          @Param("statuses") Collection<StoreMemberStatus> statuses,
                                          @Param("storeStatus") StoreStatus storeStatus);

    @Query("""
            select m from StoreMember m join fetch m.user
            where m.store.id = :storeId and (:status is null or m.status = :status)
            order by m.id
            """)
    List<StoreMember> findByStoreWithUser(@Param("storeId") Long storeId, @Param("status") StoreMemberStatus status);
}
