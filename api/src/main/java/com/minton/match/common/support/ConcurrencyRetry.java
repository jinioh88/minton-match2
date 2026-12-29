package com.minton.match.common.support;

import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Component;

/**
 * 잠금 경합으로 밀려난 작업을 다시 해 본다.
 *
 * <p><b>반드시 트랜잭션 바깥에서 불러야 한다.</b> 트랜잭션 안에서 다시 해도 그 트랜잭션은 이미 되돌리기로 표시되어 있어 소용이 없다. 한 번 할
 * 때마다 트랜잭션이 새로 시작해야 한다.
 *
 * <p>같은 행을 두고 다투다 밀려난 경우가 대부분이고, 다시 해 보면 상대가 끝낸 결과를 보게 된다. 갱신 토큰이면 "이미 쓰인 토큰"으로 판정돼 제대로 된
 * 401이 나간다.
 *
 * <p>다시 해도 안 되면 {@link CommonErrorCode#SERVICE_BUSY}로 답한다. 토큰이 쓰였는지 아닌지 모르는 상태이므로 만료로 단정하지
 * 않는다.
 */
@Component
public class ConcurrencyRetry {

    static final int MAX_ATTEMPTS = 3;

    /** 바로 다시 하면 또 부딪히므로 조금 기다린다. 횟수에 비례해 늘린다. */
    static final long BACKOFF_MILLIS = 20;

    private static final Logger log = LoggerFactory.getLogger(ConcurrencyRetry.class);

    public <T> T call(String what, Supplier<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (ConcurrencyFailureException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    log.warn("{}: {}번 다시 해도 잠금을 잡지 못했다 ({})", what, MAX_ATTEMPTS, e.getClass().getSimpleName());
                    throw new BusinessException(CommonErrorCode.SERVICE_BUSY, what + ": 잠금 경합");
                }
                log.info("{}: 잠금 경합으로 다시 한다 ({}/{})", what, attempt, MAX_ATTEMPTS);
                sleep(BACKOFF_MILLIS * attempt);
            }
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(CommonErrorCode.SERVICE_BUSY, "기다리는 중에 끊김");
        }
    }
}
