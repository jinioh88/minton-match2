package com.minton.match.notification.service.push;

import com.minton.match.notification.domain.Notification;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 앱이 FCM으로 받는 값 (app R11 ⑤⑥).
 *
 * <p>서버는 {@code notification}(제목·본문)과 {@code data}를 <b>함께</b> 보낸다. {@code notification}이 있어야
 * 앱이 꺼져 있어도 기기가 직접 알림을 보여준다. {@code data}만 보내면 iPhone에서 앱이 꺼져 있을 때 보이지 않는다.
 *
 * @param data 앱이 화면을 정하는 데 쓰는 값. <b>FCM의 {@code data}는 문자열만 담는다</b>
 */
public record PushMessage(String title, String body, String channelId, Map<String, String> data) {

    public static PushMessage of(Notification notification) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", notification.type().name());
        data.put("screen", notification.screen().name());
        data.put("meetupId", String.valueOf(notification.meetupId()));
        // 받는 회원의 번호. 기기를 다른 계정으로 쓰면 앞사람에게 온 알림이 남아 있을 수 있어,
        // 앱이 번호가 다르면 열지 않는다 (app R11 ⑤, D37). 닉네임이 아닌 이유는 잠금 화면에 보여서다(G8)
        data.put("memberId", String.valueOf(notification.memberId()));
        if (notification.applicationId() != null) {
            data.put("applicationId", String.valueOf(notification.applicationId()));
        }
        if (notification.participantId() != null) {
            data.put("participantId", String.valueOf(notification.participantId()));
        }
        return new PushMessage(
                notification.title(), notification.body(), notification.type().channelId(), Map.copyOf(data));
    }
}
