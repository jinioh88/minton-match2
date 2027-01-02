package com.minton.match.notification.service.push;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.FirebaseException;
import com.google.firebase.IncomingHttpResponse;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FCM으로 실제 푸시를 보낸다 (S13).
 *
 * <p><b>보낼 대상은 Firebase 설치 ID(FID)다.</b> 등록 토큰이 아니다 — FCM이 등록 토큰 대신 설치 ID를 받고,
 * Java Admin SDK 9.10.0부터 {@code setToken}과 {@code addAllTokens}는 deprecated다. 9.12.0에
 * {@code addAllFids}가 있는 것을 확인하고 썼다.
 *
 * <p><b>기기를 지우는 것은 {@code UNREGISTERED}뿐이다.</b> 보낸 내용이 잘못돼도 FCM은
 * {@code INVALID_ARGUMENT}로 답하는데, 그것까지 묶으면 <b>우리 쪽 실수 하나로 모두의 기기가 지워진다.</b>
 * {@code SENDER_ID_MISMATCH}도 지우지 않는다 — 그 설치 ID가 다른 프로젝트의 것이라는 뜻이라 설정을 고쳐야지
 * 기기를 지울 일이 아니다.
 *
 * <p>한 번에 보내고 <b>설치 ID마다 결과를 받는다</b>({@code sendEachForMulticast}). 결과의 차례가 보낸
 * 차례와 같아서 짝지을 수 있다.
 *
 * <p>키 내용은 어디에도 찍지 않는다. 설치 ID도 로그에 남기지 않는다 — 기기를 가리키는 값이다.
 * FCM 응답 본문도 남기지 않는다 — 키나 계정에 대한 내용이 섞여 들어올 수 있다.
 */
public class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);

    /** FCM이 한 번에 받는 대상 수. 넘으면 나눠 보낸다. */
    private static final int MAX_PER_REQUEST = 500;

    private final FirebaseMessaging messaging;

    public FcmPushSender(FirebaseMessaging messaging) {
        this.messaging = messaging;
    }

    @Override
    public List<PushSendOutcome> send(PushMessage message, List<String> installationIds) {
        List<PushSendOutcome> outcomes = new ArrayList<>(installationIds.size());
        for (int from = 0; from < installationIds.size(); from += MAX_PER_REQUEST) {
            List<String> batch =
                    installationIds.subList(from, Math.min(from + MAX_PER_REQUEST, installationIds.size()));
            outcomes.addAll(sendBatch(message, batch));
        }
        return outcomes;
    }

    private List<PushSendOutcome> sendBatch(PushMessage message, List<String> installationIds) {
        try {
            BatchResponse response = messaging.sendEachForMulticast(toMulticast(message, installationIds));
            return toOutcomes(installationIds, response);
        } catch (FirebaseMessagingException e) {
            // 요청 자체가 실패했다(인증, 연결 등). 기기 탓이 아니므로 **하나도 지우지 않고** 다시 해 본다
            String error = describe(e);
            log.warn("FCM 발송에 실패했다. 기기 {}대, 이유={}", installationIds.size(), error);
            return installationIds.stream()
                    .map(installationId -> PushSendOutcome.failed(installationId, error))
                    .toList();
        }
    }

    private MulticastMessage toMulticast(PushMessage message, List<String> installationIds) {
        return MulticastMessage.builder()
                .addAllFids(installationIds)
                // 기기가 직접 보여주는 제목과 본문. 이것이 있어야 앱이 꺼져 있어도 알림이 뜬다
                .setNotification(Notification.builder()
                        .setTitle(message.title())
                        .setBody(message.body())
                        .build())
                .setAndroidConfig(AndroidConfig.builder()
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(message.channelId())
                                .build())
                        .build())
                .putAllData(message.data())
                .build();
    }

    /** 결과의 차례는 보낸 차례와 같다. 그래서 번호로 짝지을 수 있다. */
    private List<PushSendOutcome> toOutcomes(List<String> installationIds, BatchResponse response) {
        List<SendResponse> responses = response.getResponses();
        List<PushSendOutcome> outcomes = new ArrayList<>(installationIds.size());
        for (int index = 0; index < installationIds.size(); index++) {
            String installationId = installationIds.get(index);
            SendResponse each = index < responses.size() ? responses.get(index) : null;
            outcomes.add(toOutcome(installationId, each));
        }
        return outcomes;
    }

    private PushSendOutcome toOutcome(String installationId, SendResponse response) {
        if (response == null) {
            return PushSendOutcome.failed(installationId, "NO_RESPONSE");
        }
        if (response.isSuccessful()) {
            return PushSendOutcome.sent(installationId);
        }
        FirebaseMessagingException exception = response.getException();
        MessagingErrorCode code = exception == null ? null : exception.getMessagingErrorCode();
        if (code == MessagingErrorCode.UNREGISTERED) {
            return PushSendOutcome.unregistered(installationId);
        }
        String error = describe(exception);
        if (code == null) {
            // 메시지 오류 코드가 없으면 인증이나 연결 문제다. 처음 붙일 때 이것이 유일한 실마리라 꼭 남긴다
            log.warn("FCM이 이유 없이 거절했다. 이유={}", error);
        }
        return PushSendOutcome.failed(installationId, error);
    }

    /**
     * 실패의 이유를 사람이 읽을 수 있게 만든다.
     *
     * <p><b>{@code getMessagingErrorCode()}는 인증이나 연결 문제일 때 비어 있다.</b> 그것만 적으면
     * {@code null}이라는 글자만 남아 무엇이 잘못됐는지 알 수 없다 (2027-01-02에 공통 세션이 가짜 키로 찾음).
     * 그래서 없으면 {@code ErrorCode}와 HTTP 상태, <b>원인 예외의 종류</b>까지 적는다.
     *
     * <p>셋을 다 적는 이유가 있다. <b>접근 토큰을 받는 단계에서 실패하면 FCM에 닿지도 못해 HTTP 상태가
     * 없다</b> — 가짜 키가 그랬다. 그때는 원인 예외의 종류가 유일한 실마리다. 키 문제(토큰 응답 오류)와
     * 연결 문제(이름 풀기 실패, 시간 초과)를 그것으로 가른다.
     *
     * <p>응답 본문과 예외 메시지는 적지 않는다. 키나 계정에 대한 내용, 파일 경로가 섞여 들어올 수 있다.
     * <b>종류 이름만</b> 남긴다.
     */
    private String describe(FirebaseException exception) {
        if (exception == null) {
            return "UNKNOWN";
        }
        MessagingErrorCode messagingCode = exception instanceof FirebaseMessagingException messaging
                ? messaging.getMessagingErrorCode()
                : null;
        if (messagingCode != null) {
            return messagingCode.name();
        }
        StringBuilder described = new StringBuilder(String.valueOf(exception.getErrorCode()));
        IncomingHttpResponse response = exception.getHttpResponse();
        if (response != null) {
            described.append(" (HTTP ").append(response.getStatusCode()).append(')');
        }
        Throwable cause = exception.getCause();
        if (cause != null) {
            described.append(" <- ").append(cause.getClass().getSimpleName());
        }
        return described.toString();
    }
}
