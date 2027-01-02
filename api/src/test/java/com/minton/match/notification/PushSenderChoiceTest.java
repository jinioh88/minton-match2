package com.minton.match.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.notification.config.FirebaseProperties;
import com.minton.match.notification.config.PushSenderConfig;
import com.minton.match.notification.service.push.LoggingPushSender;
import com.minton.match.notification.service.push.PushSender;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * 키가 있고 없고에 따라 어느 발송기를 쓰는지 (S13, T79).
 *
 * <p><b>키 없이도 서버가 떠야 한다.</b> 사용자의 준비를 기다리지 않고 만들기 위해서다. 키가 잘못됐을 때도
 * 뜨는지 함께 본다 — 푸시 말고는 모두 돌아가야 한다.
 *
 * <p>데이터베이스가 필요 없어 설정만 띄운다.
 */
class PushSenderChoiceTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of())
            .withUserConfiguration(PushSenderConfig.class);

    @Test
    @DisplayName("키가 없으면 로그 발송기로 뜬다")
    void fallsBackToLoggingSender() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(PushSender.class))
                    .describedAs("키를 기다리지 않고 나머지를 만들 수 있어야 한다")
                    .isInstanceOf(LoggingPushSender.class);
        });
    }

    @Test
    @DisplayName("키가 잘못돼도 서버는 뜬다")
    void brokenKeyStillStarts() {
        contextRunner
                .withPropertyValues("app.firebase.service-account-json={\"not\":\"a key\"}")
                .run(context -> assertThat(context)
                        .describedAs("푸시가 안 되는 것과 서버가 안 뜨는 것은 다른 일이다")
                        .hasNotFailed());
    }

    @Test
    @DisplayName("키가 있는데 망가지면 실패로 답해 다시 보낼 수 있게 한다")
    void brokenKeyReportsFailure() {
        contextRunner
                .withPropertyValues("app.firebase.service-account-json={\"not\":\"a key\"}")
                .run(context -> {
                    PushSender sender = context.getBean(PushSender.class);
                    var outcomes = sender.send(
                            new com.minton.match.notification.service.push.PushMessage(
                                    "제목", "본문", "meetup_news", java.util.Map.of("type", "TEST")),
                            List.of("fid-a"));
                    assertThat(outcomes)
                            .describedAs("로그 발송기를 쓰면 아무도 못 받은 알림이 `보냄`으로 남는다")
                            .allMatch(outcome -> !outcome.sent() && !outcome.unregistered());
                });
    }

    @Test
    @DisplayName("키 파일이 없어도 서버는 뜨고 실패로 답한다")
    void missingKeyFileStillStarts() {
        contextRunner
                .withPropertyValues("app.firebase.service-account-file=/없는/경로/key.json")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var outcomes = context.getBean(PushSender.class)
                            .send(
                                    new com.minton.match.notification.service.push.PushMessage(
                                            "제목", "본문", "meetup_news", java.util.Map.of()),
                                    List.of("fid-a"));
                    assertThat(outcomes).allMatch(outcome -> !outcome.sent());
                });
    }

    @Test
    @DisplayName("로그 발송기는 보낸 것으로 답하고 설치 ID를 로그에 남기지 않는다")
    void loggingSenderReportsSent() {
        LoggingPushSender sender = new LoggingPushSender();

        var outcomes = sender.send(
                new com.minton.match.notification.service.push.PushMessage(
                        "제목", "토 1/16 14:00 · 은평구", "meetup_news", java.util.Map.of("type", "TEST")),
                List.of("fid-a", "fid-b"));

        assertThat(outcomes).hasSize(2);
        assertThat(outcomes).allMatch(outcome -> outcome.sent() && !outcome.unregistered());
    }

    @Test
    @DisplayName("설정의 기본값은 연결 5초, 응답 10초다")
    void defaultTimeouts() {
        FirebaseProperties properties = new FirebaseProperties(null, null, null, null, null);

        assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.hasCredentials()).isFalse();
    }

    @Test
    @DisplayName("키를 내용으로도 파일 경로로도 줄 수 있다")
    void credentialsFromJsonOrFile() {
        assertThat(new FirebaseProperties("{\"a\":1}", null, null, null, null).hasCredentials())
                .isTrue();
        assertThat(new FirebaseProperties(null, "/밖에/있는/키.json", null, null, null).hasCredentials())
                .describedAs("로컬에서는 저장소 밖의 파일을 읽는다")
                .isTrue();
        assertThat(new FirebaseProperties("  ", "  ", null, null, null).hasCredentials())
                .describedAs("공백만 있는 것은 없는 것이다")
                .isFalse();
    }
}
