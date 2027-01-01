package com.seungwon.hrreward.user.repository;

import com.seungwon.hrreward.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByLoginId(String loginId);

    boolean existsByLoginId(String loginId);

    // 토큰 검증 시 Redis 캐시가 비었을 때만 쓴다. 엔티티 전체 대신 세대 값만 읽는다
    @Query("select u.sessionGeneration from User u where u.id = :id")
    Optional<Long> findSessionGeneration(@Param("id") Long id);
}
