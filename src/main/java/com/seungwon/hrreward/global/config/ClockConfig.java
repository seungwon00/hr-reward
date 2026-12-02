package com.seungwon.hrreward.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

// 근무 일정·출퇴근의 "현재 시각" 기준. 서버 JVM 타임존(UTC 등)과 무관하게 Asia/Seoul로 고정하고, 테스트에서는 고정 시계로 바꾼다
@Configuration
public class ClockConfig {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(ZONE);
    }
}
