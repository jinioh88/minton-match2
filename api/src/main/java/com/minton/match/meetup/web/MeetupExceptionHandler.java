package com.minton.match.meetup.web;

import com.minton.match.meetup.error.MeetupDuplicatedException;
import com.minton.match.meetup.web.dto.MeetupConflictResponse;
import com.minton.match.meetup.web.dto.MeetupVersionConflictResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 모집 글에서 응답 형식이 다른 두 가지 — 같은 글을 또 올렸을 때(D35)와 그사이 다른 기기가 먼저 고쳤을 때(web R9 ⑥).
 *
 * <p>공통 오류 처리보다 먼저 보도록 순서를 앞에 둔다. 공통 처리는 {@code BusinessException}을 모두 받아 가므로, 뒤에 두면 여기까지 오지
 * 않는다.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class MeetupExceptionHandler {

    @ExceptionHandler(MeetupDuplicatedException.class)
    public ResponseEntity<MeetupConflictResponse> handleDuplicated(MeetupDuplicatedException e) {
        return ResponseEntity.status(e.errorCode().status())
                .body(new MeetupConflictResponse(
                        e.errorCode().code(), e.errorCode().message(), e.meetupId()));
    }

    /**
     * 그사이 다른 기기나 웹에서 먼저 고쳤다 (web R9 ⑥).
     *
     * <p>응답에 <b>지금 상세</b>를 담는다. 화면은 고치던 내용을 버리고 이 값으로 다시 채우므로, 오류만 돌려주면 한 번 더 조회해야 한다.
     * 상세는 컨트롤러가 만들어 예외에 실어 보낸다 — 여기서 만들면 조립기를 주입해야 하고, 그러면 웹 조각만 띄우는 다른 테스트가 깨진다.
     */
    @ExceptionHandler(MeetupVersionConflictException.class)
    public ResponseEntity<MeetupVersionConflictResponse> handleVersionMismatch(MeetupVersionConflictException e) {
        return ResponseEntity.status(e.errorCode().status())
                .body(new MeetupVersionConflictResponse(
                        e.errorCode().code(), e.errorCode().message(), e.current()));
    }
}
