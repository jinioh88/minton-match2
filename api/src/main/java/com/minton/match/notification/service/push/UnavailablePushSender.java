package com.minton.match.notification.service.push;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 키가 <b>있는데 읽지 못했을 때</b> 쓰는 발송기. 늘 실패로 답한다.
 *
 * <p>이때 로그 발송기를 쓰면 안 된다. 그쪽은 <b>보낸 것으로 답해</b> 알림이 {@code SENT}로 남는데,
 * 운영에서는 아무도 받지 못한 알림이 보낸 것으로 기록된다 (2027-01-02에 공통 세션이 짚음).
 *
 * <p>실패로 답하면 알림이 다시 할 차례로 남는다. 키를 고치고 서버를 다시 띄우면 그 알림들이 나간다.
 *
 * <p><b>키를 아예 두지 않은 것과는 다르다.</b> 그때는 푸시를 붙이기 전이므로 로그 발송기가 맞다.
 */
public class UnavailablePushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(UnavailablePushSender.class);

    private final String reason;

    public UnavailablePushSender(String reason) {
        this.reason = reason;
    }

    @Override
    public List<PushSendOutcome> send(PushMessage message, List<String> installationIds) {
        log.warn("Firebase 키를 쓸 수 없어 푸시를 보내지 못했다. 기기 {}대, 이유={}", installationIds.size(), reason);
        return installationIds.stream()
                .map(installationId -> PushSendOutcome.failed(installationId, reason))
                .toList();
    }
}
