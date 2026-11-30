package com.seungwon.hrreward.store.repository;

import com.seungwon.hrreward.store.domain.StoreInvitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StoreInvitationRepository extends JpaRepository<StoreInvitation, Long> {

    Optional<StoreInvitation> findByCode(String code);

    boolean existsByCode(String code);

    // 가입 신청 시 usedCount 동시 증가를 막기 위한 SELECT ... FOR UPDATE (트랜잭션 끝까지 행 잠금)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from StoreInvitation i where i.code = :code")
    Optional<StoreInvitation> findByCodeForUpdate(@Param("code") String code);

    // 매장에서 폐기되지 않은 초대(최대 1개)
    Optional<StoreInvitation> findByActiveStoreId(Long storeId);
}
