package com.seungwon.hrreward.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// 정해진 시각에 도는 작업 (학생 파기 배치). 각 작업의 cron이 "-"이면 등록되지 않는다
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
