package com.minton.match.support;

import com.minton.match.notification.service.push.PushMessage;
import com.minton.match.notification.service.push.PushSendOutcome;
import com.minton.match.notification.service.push.PushSender;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 테스트용 발송기. 보낸 것을 적어 두고, 실패와 지연을 꾸밀 수 있다.
 *
 * <p>Firebase 없이 확인할 수 있는 것을 여기서 다 본다 — 무엇이 몇 번 갔는지, 기기 하나만 실패했을 때의 재시도,
 * 끊긴 설치 ID를 지우는 것, 발송이 느려도 요청이 느려지지 않는 것.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RecordingPushSender {

    @Bean
    @Primary
    Recorder recordingPushSender() {
        return new Recorder();
    }

    /** 보낸 것을 적어 두는 발송기. 테스트마다 {@link #reset()}으로 비운다. */
    public static class Recorder implements PushSender {

        private final List<Sent> sent = new CopyOnWriteArrayList<>();
        private final Set<String> unregistered = new HashSet<>();
        private final Set<String> failing = new HashSet<>();
        private final Set<String> throwing = new HashSet<>();
        private volatile long delayMillis;
        private volatile Runnable onSend;

        @Override
        public List<PushSendOutcome> send(PushMessage message, List<String> installationIds) {
            for (String installationId : installationIds) {
                if (throwing.contains(installationId)) {
                    throw new IllegalStateException("꾸며 낸 터짐: " + installationId);
                }
            }
            Runnable hook = onSend;
            if (hook != null) {
                // 보내는 **도중에** 일어나는 일을 꾸민다 — 기기가 지워지거나, 밖에서 상태를 들여다보거나
                hook.run();
            }
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            List<PushSendOutcome> outcomes = new ArrayList<>();
            for (String installationId : installationIds) {
                if (unregistered.contains(installationId)) {
                    outcomes.add(PushSendOutcome.unregistered(installationId));
                } else if (failing.contains(installationId)) {
                    outcomes.add(PushSendOutcome.failed(installationId, "꾸며 낸 실패"));
                } else {
                    sent.add(new Sent(message, installationId));
                    outcomes.add(PushSendOutcome.sent(installationId));
                }
            }
            return outcomes;
        }

        public void reset() {
            sent.clear();
            unregistered.clear();
            failing.clear();
            throwing.clear();
            delayMillis = 0;
            onSend = null;
        }

        /** 이 설치 ID를 보내려 하면 <b>예외를 던진다.</b> 알림 하나가 터져도 뒤가 가는지 볼 때 쓴다. */
        public void markThrowing(String installationId) {
            throwing.add(installationId);
        }

        /**
         * 보내는 도중에 할 일. 한 번 정하면 보낼 때마다 돈다.
         *
         * <p>보내는 사이에 기기가 지워지는 경우나, 그때 상태가 `보내는 중`인지를 꾸미는 데 쓴다.
         */
        public void onSend(Runnable hook) {
            this.onSend = hook;
        }

        /** 이 설치 ID는 FCM이 `등록이 끝났다`고 답한다. 기기 행이 지워져야 한다. */
        public void markUnregistered(String installationId) {
            unregistered.add(installationId);
        }

        /** 이 설치 ID는 그냥 실패한다. <b>기기를 지우면 안 된다.</b> */
        public void markFailing(String installationId) {
            failing.add(installationId);
        }

        public void clearFailing(String installationId) {
            failing.remove(installationId);
        }

        /** 발송을 이만큼 멈춘다. 요청이 발송을 기다리지 않는지 볼 때 쓴다. */
        public void delay(long millis) {
            this.delayMillis = millis;
        }

        public List<Sent> sent() {
            return List.copyOf(sent);
        }

        public long countTo(String installationId) {
            return sent.stream().filter(each -> each.installationId().equals(installationId)).count();
        }

        public record Sent(PushMessage message, String installationId) {}
    }
}
