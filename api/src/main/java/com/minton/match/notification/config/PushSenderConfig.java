package com.minton.match.notification.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.minton.match.notification.service.push.FcmPushSender;
import com.minton.match.notification.service.push.LoggingPushSender;
import com.minton.match.notification.service.push.PushSender;
import com.minton.match.notification.service.push.UnavailablePushSender;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 푸시를 실제로 보낼 곳을 고른다 (S13).
 *
 * <p><b>키가 있으면 FCM, 없으면 로그 발송기다.</b> 키 없이도 서버가 뜨고 나머지 기능이 돌아간다 — 사용자의
 * 준비를 기다리지 않고 만들기 위해서다. 알림이 바르게 저장되는지, 같은 알림이 두 번 가지 않는지, 받을 사람을
 * 바르게 고르는지는 모두 키 없이 확인한다.
 *
 * <p>고르는 것을 설정에서 한 번에 하는 이유는, {@code @ConditionalOnMissingBean}으로 서로를 피하게 하면
 * 빈이 만들어지는 차례에 따라 달라져 <b>뜰 때마다 다른 발송기가 쓰일 수 있어서</b>다.
 *
 * <p><b>키 내용도 파일 경로도 로그에 남기지 않는다.</b> 어느 쪽에서 읽었는지까지만 적는다. 읽기에 실패했을
 * 때도 예외를 통째로 남기지 않는다 — 파일을 찾지 못하면 경로가 그 메시지에 들어 있다.
 *
 * <p>키가 <b>아예 없는 것</b>과 <b>있는데 읽지 못한 것</b>을 가른다. 앞은 아직 푸시를 붙이기 전이라 로그
 * 발송기가 맞고, 뒤는 고장이라 {@link UnavailablePushSender}로 실패를 남겨야 한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FirebaseProperties.class)
public class PushSenderConfig {

    private static final Logger log = LoggerFactory.getLogger(PushSenderConfig.class);

    /** 우리가 쓰는 Firebase 앱의 이름. 기본 앱과 섞이지 않게 따로 둔다. */
    private static final String APP_NAME = "minton-match";

    @Bean
    PushSender pushSender(FirebaseProperties properties) {
        if (!properties.hasCredentials()) {
            log.info("Firebase 키가 없어 로그 발송기로 뜬다. 푸시는 실제로 나가지 않는다");
            return new LoggingPushSender();
        }
        try {
            return new FcmPushSender(FirebaseMessaging.getInstance(firebaseApp(properties)));
        } catch (IOException | RuntimeException e) {
            // 키가 잘못됐어도 **서버는 떠야 한다.** 푸시 말고는 모두 돌아간다.
            // 다만 **로그 발송기를 쓰지 않는다** — 그쪽은 보낸 것으로 답해, 아무도 받지 못한 알림이
            // `보냄`으로 남는다. 실패로 답해야 키를 고친 뒤에 다시 나간다 (2027-01-02에 공통 세션이 짚음).
            // 예외는 통째로 남기지 않는다 — 키 파일 경로가 메시지에 들어 있다
            log.error("Firebase 키를 읽지 못했다. 푸시는 실패로 남아 다시 보낸다. 이유={}", e.getClass().getSimpleName());
            return new UnavailablePushSender("키를 읽지 못함");
        }
    }

    private FirebaseApp firebaseApp(FirebaseProperties properties) throws IOException {
        for (FirebaseApp existing : FirebaseApp.getApps()) {
            if (APP_NAME.equals(existing.getName())) {
                return existing;
            }
        }
        FirebaseOptions.Builder options = FirebaseOptions.builder()
                .setCredentials(credentials(properties))
                .setConnectTimeout((int) properties.connectTimeout().toMillis())
                .setReadTimeout((int) properties.readTimeout().toMillis());
        // 프로젝트 ID는 보통 적지 않는다. 서비스 계정 키 안에 들어 있어 SDK가 거기서 읽는다
        if (properties.projectId() != null && !properties.projectId().isBlank()) {
            options.setProjectId(properties.projectId());
        }
        return FirebaseApp.initializeApp(options.build(), APP_NAME);
    }

    /**
     * 서비스 계정 키를 읽는다.
     *
     * <p>내용({@code serviceAccountJson})이 있으면 그것을 쓰고, 없으면 <b>저장소 밖의 파일</b>
     * ({@code serviceAccountFile})을 읽는다. 로컬에서 내용을 환경 변수에 넣지 않고도 돌려 보기 위해서다.
     *
     * <p><b>읽은 내용도 경로도 어디에도 찍지 않는다.</b> 실패했을 때 예외를 통째로 남기지 않는 것도 같은 이유다 —
     * 파일을 찾지 못하면 경로가 그 메시지에 들어 있다.
     */
    private GoogleCredentials credentials(FirebaseProperties properties) throws IOException {
        if (properties.serviceAccountJson() != null && !properties.serviceAccountJson().isBlank()) {
            try (InputStream in = new ByteArrayInputStream(
                    properties.serviceAccountJson().getBytes(StandardCharsets.UTF_8))) {
                log.info("Firebase 키를 환경 변수에서 읽는다");
                return GoogleCredentials.fromStream(in);
            }
        }
        Path path = Path.of(properties.serviceAccountFile());
        try (InputStream in = Files.newInputStream(path)) {
            // 경로도 남기지 않는다. 키가 어디 있는지는 로그에 적을 것이 아니다
            log.info("Firebase 키를 파일에서 읽는다");
            return GoogleCredentials.fromStream(in);
        }
    }
}
