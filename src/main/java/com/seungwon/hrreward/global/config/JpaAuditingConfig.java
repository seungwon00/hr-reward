package com.seungwon.hrreward.global.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

// @SpringBootApplication에 두면 @WebMvcTest 같은 슬라이스 테스트에서 JPA 빈이 없어 실패하므로 분리.
// created_at/updated_at도 앱 Clock(Asia/Seoul)을 따른다: 기본값(JVM 시간대)이면 운영 서버가 UTC일 때
// 앱 시계로 남기는 시각(등원·출근 등)과 9시간 어긋난다. Clock 빈이 없는 슬라이스 테스트는 Asia/Seoul 시스템 시계
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = JpaAuditingConfig.DATE_TIME_PROVIDER)
public class JpaAuditingConfig {

    static final String DATE_TIME_PROVIDER = "auditingDateTimeProvider";

    @Bean(DATE_TIME_PROVIDER)
    public DateTimeProvider auditingDateTimeProvider(ObjectProvider<Clock> clock) {
        return () -> Optional.of(LocalDateTime.now(clock.getIfAvailable(() -> Clock.system(ClockConfig.ZONE))));
    }
}
