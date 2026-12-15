package com.seungwon.hrreward.studentpoint.repository;

import com.seungwon.hrreward.studentpoint.domain.PointExchangeItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PointExchangeItemRepository extends JpaRepository<PointExchangeItem, Long> {

    @Query("select i from PointExchangeItem i join fetch i.template where i.id = :id and i.store.id = :storeId")
    Optional<PointExchangeItem> findByIdAndStoreId(@Param("id") Long id, @Param("storeId") Long storeId);

    // 켜진 상품 먼저, 싼 순서
    @Query("""
            select i from PointExchangeItem i join fetch i.template
            where i.store.id = :storeId
            order by i.active desc, i.price, i.id
            """)
    List<PointExchangeItem> findByStore(@Param("storeId") Long storeId);
}
