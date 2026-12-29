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

    static final int MAX_ATTEMPTS = 5;

    /**
     * 다시 하기 전에 기다리는 시간. 횟수에 비례해 늘린다.
     *
     * <p>잠금을 기다리지 않고 바로 실패하도록 해 두었으므로(`FOR UPDATE NOWAIT`), 여기서 기다리는 시간이 곧 "상대가 끝낼 때까지 주는
     * 시간"이다. 너무 짧으면 상대가 커밋하기도 전에 포기해 멀쩡한 요청에 503을 내보낸다. 여덟 건이 한꺼번에 들어와도 버티도록 잡았다.
     *
     * <p>다 써도 1초를 넘지 않는다. 기다리는 횟수는 네 번(마지막은 기다리지 않고 포기)이고, 한 번에 {@code 50 * 횟수}에 흩뜨리는 시간
     * {@code 0~50}을 더하므로 최대 696밀리초다. MySQL의 기본 잠금 대기 50초와 비교하면 훨씬 짧다.
     */
    static final long BACKOFF_MILLIS = 50;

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
                sleep(backoffMillis(attempt));
            }
        }
    }

    /** 여럿이 한꺼번에 밀려났을 때 같은 순간에 다시 몰리지 않도록 조금씩 흩뜨린다. */
    private long backoffMillis(int attempt) {
        return BACKOFF_MILLIS * attempt + java.util.concurrent.ThreadLocalRandom.current().nextLong(BACKOFF_MILLIS);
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
