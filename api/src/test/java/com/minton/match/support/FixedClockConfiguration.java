package com.minton.match.support;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** 시각을 고정해 토큰 만료와 급수 변경일을 확인할 수 있게 한다. */
@TestConfiguration(proxyBeanMethods = false)
public class FixedClockConfiguration {

    public static final Instant FIXED_NOW = Instant.parse("2026-12-23T00:00:00Z");

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock(FIXED_NOW);
    }

    /** 테스트 중에 시각을 옮길 수 있는 시계. */
    public static class MutableClock extends Clock {

        private Instant now;

        public MutableClock(Instant now) {
            this.now = now;
        }

        public void set(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
