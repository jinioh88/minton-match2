package com.minton.match.common.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minton.match.common.error.BusinessException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;

class ConcurrencyRetryTest {

    private final ConcurrencyRetry retry = new ConcurrencyRetry();

    @Test
    @DisplayName("한 번 밀려나도 다시 해서 끝낸다")
    void retriesAfterOneFailure() {
        AtomicInteger calls = new AtomicInteger();

        String result = retry.call("시험", () -> {
            if (calls.incrementAndGet() == 1) {
                throw new CannotAcquireLockException("Lock wait timeout exceeded");
            }
            return "끝냈다";
        });

        assertThat(result).isEqualTo("끝냈다");
        assertThat(calls).hasValue(2);
    }

    @Test
    @DisplayName("교착 상태로 밀려난 것도 다시 한다")
    void retriesOnDeadlock() {
        AtomicInteger calls = new AtomicInteger();

        retry.call("시험", () -> {
            if (calls.incrementAndGet() < ConcurrencyRetry.MAX_ATTEMPTS) {
                // CannotAcquireLockException의 형제 클래스다. 이것도 잡아야 한다.
                throw new DeadlockLoserDataAccessException("Deadlock found", null);
            }
            return "끝냈다";
        });

        assertThat(calls).hasValue(ConcurrencyRetry.MAX_ATTEMPTS);
    }

    @Test
    @DisplayName("끝까지 밀려나면 다시 보내 달라고 답한다")
    void givesUpWithServiceBusy() {
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> retry.call("시험", () -> {
                    calls.incrementAndGet();
                    throw new CannotAcquireLockException("Lock wait timeout exceeded");
                }))
                .isInstanceOf(BusinessException.class)
                .describedAs("토큰이 쓰였는지 모르므로 만료(401)로 단정하면 안 된다")
                .hasMessageContaining("SERVICE_BUSY");

        assertThat(calls).hasValue(ConcurrencyRetry.MAX_ATTEMPTS);
    }

    @Test
    @DisplayName("잠금 경합이 아닌 오류는 그대로 올려보낸다")
    void otherErrorsAreNotRetried() {
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> retry.call("시험", () -> {
                    calls.incrementAndGet();
                    throw new IllegalStateException("다른 문제");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(calls).describedAs("다시 하면 안 된다").hasValue(1);
    }
}
