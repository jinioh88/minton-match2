package com.minton.match.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.notification.service.NotificationTrigger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * <b>스케줄링을 켠 채로도 서버가 뜨는지.</b>
 *
 * <p>나머지 테스트는 {@code test} 프로필에서 스케줄링을 끈다. 시각을 고정해 두고 확인하는데 배치가 끼어들면
 * 결과를 믿을 수 없기 때문이다. 그런데 그 탓에 <b>스케줄링이 켜져야만 생기는 빈 때문에 서버가 뜨지 않는 문제를
 * 테스트가 놓쳤다.</b>
 *
 * <p>2027-01-02에 app 세션이 실제 서버를 띄워 찾았다 — {@link NotificationTrigger}가
 * {@code TaskExecutor}를 타입으로만 받는데, 스케줄링이 켜지면 {@code taskScheduler}가 더 생겨 빈이 둘이
 * 되어 시작에 실패했다. 테스트는 모두 통과하는데 서버는 뜨지 않았다.
 *
 * <p>그래서 이 테스트만 스케줄링을 켜고 <b>뜨는지만</b> 본다. 실제로 도는 작업은 여기서 보지 않는다.
 */
@IntegrationTest
@Import(SchedulingContextTest.SchedulingOn.class)
class SchedulingContextTest {

    @Autowired
    private NotificationTrigger trigger;

    @Test
    @DisplayName("정해진 간격으로 도는 작업을 켜도 서버가 뜬다")
    void contextLoadsWithScheduling() {
        assertThat(trigger).describedAs("빈이 둘이면 여기까지 오지 못한다").isNotNull();
    }

    /**
     * {@code SchedulingConfig}는 {@code test} 프로필에서 꺼져 있어, 여기서만 따로 켠다.
     *
     * <p>{@code @TestConfiguration}이어야 한다. 그냥 {@code @Configuration}으로 두면 이것이 <b>애플리케이션
     * 설정을 대신해</b> 아무것도 뜨지 않는다.
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableScheduling
    static class SchedulingOn {}
}
