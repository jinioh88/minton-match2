package com.minton.match.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 정해진 간격으로 도는 작업을 켠다 — 모집 글 자동 마감(B6), 모임 전 안내(N6), 빈자리 알림(S14), 알림 발송과 기록 삭제(N14).
 *
 * <p>테스트에서는 켜지 않는다. 시각을 고정해 두고 확인하는데 배치가 끼어들면 결과를 믿을 수 없다. 작업 자체는 서비스를 직접 불러 확인한다.
 */
@Profile("!test")
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfig {}
