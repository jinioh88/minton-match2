package com.minton.match.notification.service.push;

import java.util.List;

/**
 * 실제로 푸시를 보내는 곳.
 *
 * <p>구현이 둘이다 — 운영은 FCM, 로컬과 테스트는 로그에 적기만 하는 것이다. 설정 값 하나로 고른다.
 * <b>Firebase 값이 없어도 서버가 뜨고 나머지 기능이 돌아간다.</b> 사용자의 준비를 기다리지 않고 만들려는 것이다.
 */
public interface PushSender {

    /**
     * 이 기기들로 보낸다.
     *
     * @param installationIds Firebase 설치 ID. 빈 목록이면 부르지 않는다
     * @return 설치 ID마다의 결과. 보낸 것과 실패한 것, <b>등록이 끝난 것</b>을 가른다
     */
    List<PushSendOutcome> send(PushMessage message, List<String> installationIds);
}
