package com.seungwon.hrreward.attendance;

import com.seungwon.hrreward.global.config.ClockConfig;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

// 테스트에서 "지금"을 옮길 수 있는 Asia/Seoul 시계
public class MutableClock extends Clock {

    private volatile Instant instant = Instant.now();

    public void setNow(LocalDateTime now) {
        this.instant = now.atZone(ClockConfig.ZONE).toInstant();
    }

    public void reset() {
        this.instant = Instant.now();
    }

    @Override
    public ZoneId getZone() {
        return ClockConfig.ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(instant, zone);
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
