package com.minton.match.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** 애플리케이션 전체를 띄우고 실제 MySQL에 붙는 테스트. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({
    TestcontainersConfiguration.class,
    FixedClockConfiguration.class,
    StubSocialVerifier.class,
    SqlRecordingConfiguration.class
})
@ActiveProfiles("test")
public @interface IntegrationTest {}
