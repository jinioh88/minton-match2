package com.minton.match.notification.service.push;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 로그에 적기만 하는 발송기. <b>Firebase 값이 없을 때 쓴다.</b>
 *
 * <p>이것이 있어서 서비스 계정 키를 기다리지 않고 알림을 만들 수 있다. 알림 행이 바르게 저장되는지, 같은 알림이
 * 두 번 가지 않는지, 받을 사람을 바르게 고르는지는 모두 FCM 없이 확인한다.
 *
 * <p>어느 쪽을 쓸지는 {@code PushSenderConfig}가 고른다. 빈이 서로를 피하게 두면 만들어지는 차례에 따라
 * 달라져, 뜰 때마다 다른 발송기가 쓰일 수 있다.
 *
 * <p><b>설치 ID를 로그에 적지 않는다.</b> 기기를 가리키는 값이라 오류 로그에 개인정보를 남기지 않는다는
 * 원칙에 걸린다. 몇 대에 보냈는지까지만 적는다.
 */
public class LoggingPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public List<PushSendOutcome> send(PushMessage message, List<String> installationIds) {
        log.info(
                "푸시(로그 발송기) 종류={} 화면={} 기기={}대 제목={}",
                message.data().get("type"),
                message.data().get("screen"),
                installationIds.size(),
                message.title());
        return installationIds.stream().map(PushSendOutcome::sent).toList();
    }
}
