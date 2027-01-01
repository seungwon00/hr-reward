package com.seungwon.hrreward.attendance;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

// 시계를 옮길 수 있는 테스트용 설정. 같은 클래스를 import해야 테스트 컨텍스트가 하나로 공유된다
// (내용이 같아도 클래스가 다르면 컨텍스트가 따로 생긴다)
@TestConfiguration(proxyBeanMethods = false)
public class MutableClockTestConfig {

    @Bean
    @Primary
    MutableClock mutableClock() {
        return new MutableClock();
    }
}
