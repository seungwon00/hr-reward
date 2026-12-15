package com.seungwon.hrreward.kiosk.repository;

import com.seungwon.hrreward.kiosk.domain.KioskDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface KioskDeviceRepository extends JpaRepository<KioskDevice, Long> {

    Optional<KioskDevice> findByIdAndStoreId(Long id, Long storeId);

    // 자격 확인은 매 요청 한 번: 학원 상태·종류도 함께 본다
    @Query("select d from KioskDevice d join fetch d.store where d.tokenHash = :tokenHash")
    Optional<KioskDevice> findByTokenHash(@Param("tokenHash") String tokenHash);

    @Query("select d from KioskDevice d join fetch d.store where d.pairingCodeHash = :codeHash")
    Optional<KioskDevice> findByPairingCodeHash(@Param("codeHash") String codeHash);

    // 사용 중인 것 먼저(사용 중지는 뒤로), 추가한 순서
    @Query("""
            select d from KioskDevice d
            where d.store.id = :storeId
            order by case when d.status = com.seungwon.hrreward.kiosk.domain.KioskDeviceStatus.REVOKED then 1 else 0 end,
                     d.id
            """)
    List<KioskDevice> findByStore(@Param("storeId") Long storeId);
}
