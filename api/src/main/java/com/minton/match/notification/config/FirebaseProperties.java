package com.minton.match.notification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Firebase 설정 (S13).
 *
 * <p><b>서비스 계정 키는 저장소에 두지 않는다.</b> 두 가지로 받는다.
 *
 * <ul>
 *   <li>{@code serviceAccountJson}: 키 내용 통째로. <b>운영은 이쪽이다</b> — 컨테이너로 배포할 때 파일을 따로
 *       넣지 않아도 된다
 *   <li>{@code serviceAccountFile}: <b>저장소 밖</b>의 파일 경로. 로컬에서 쓴다. 내용을 환경 변수에 넣지 않고도
 *       돌려 볼 수 있다
 * </ul>
 *
 * <p>둘 다 없으면 <b>로그 발송기로 뜬다.</b> 서버가 죽지 않으므로 키를 기다리지 않고 나머지를 만들 수 있다.
 *
 * <p><b>키 내용을 로그와 오류 메시지에 남기지 않는다.</b> 이 설정을 문자열로 찍는 코드를 두지 않는다.
 *
 * @param projectId 프로젝트 ID. <b>보통 필요 없다</b> — 서비스 계정 키 안에 들어 있어 SDK가 거기서 읽는다.
 *     키와 다른 프로젝트로 보내야 할 때만 쓴다
 */
@ConfigurationProperties(prefix = "app.firebase")
public record FirebaseProperties(
        String serviceAccountJson,
        String serviceAccountFile,
        String projectId,
        Duration connectTimeout,
        Duration readTimeout) {

    public FirebaseProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(10) : readTimeout;
    }

    /** 키가 있는지. 없으면 로그 발송기를 쓴다. */
    public boolean hasCredentials() {
        return notBlank(serviceAccountJson) || notBlank(serviceAccountFile);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
