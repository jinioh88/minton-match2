package com.minton.match.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 정해진 간격으로 도는 작업을 켠다. 지금은 모집 글 자동 마감(B6)뿐이다.
 *
 * <p>테스트에서는 켜지 않는다. 시각을 고정해 두고 확인하는데 배치가 끼어들면 결과를 믿을 수 없다. 자동 마감 자체는 서비스를 직접 불러 확인한다.
 */
@Profile("!test")
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfig {}
