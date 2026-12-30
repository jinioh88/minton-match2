package com.minton.match.meetup.web;

import com.minton.match.meetup.error.MeetupDuplicatedException;
import com.minton.match.meetup.web.dto.MeetupConflictResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 같은 글을 또 올렸을 때만 응답 형식이 다르다 (D35).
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
}
