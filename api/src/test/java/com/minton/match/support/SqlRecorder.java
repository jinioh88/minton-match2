package com.minton.match.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * 오간 SQL을 순서대로 적어 둔다.
 *
 * <p><b>무엇을 확인하려고 두었나.</b> MySQL의 기본 격리 수준({@code REPEATABLE READ})에서는 그 트랜잭션의
 * <b>첫 조회가 스냅숏을 정한다.</b> 그래서 인원을 세거나 상태를 보기 전에 글 행을 잠그는 것만으로는 부족하고,
 * <b>잠그는 조회가 첫 번째여야</b> 한다. 먼저 뭔가를 읽고 나서 잠그면 그 뒤의 조회가 모두 옛 시점을 본다.
 *
 * <p>이것은 동시 요청 테스트로는 잘 잡히지 않는다. 같은 순간에 출발시키면 모두 잠금 경합으로 밀려나 새
 * 트랜잭션에서 다시 하고, 그때는 스냅숏도 새로 잡혀 맞는 답이 나오기 때문이다. 2027-01-01에 공통 세션이
 * 출발을 조금 어긋나게 해서야 재현했다. 그래서 순서 자체를 확인한다.
 *
 * <p>요청은 톰캣의 다른 실이 처리하므로 실별로 두지 않고 하나에 모은다. 테스트는 한 번에 하나씩 돈다.
 */
public final class SqlRecorder implements StatementInspector {

    private static final List<String> STATEMENTS = Collections.synchronizedList(new ArrayList<>());

    private static volatile boolean recording;

    /** 여기서부터 적기 시작한다. */
    public static void start() {
        STATEMENTS.clear();
        recording = true;
    }

    /** 적기를 멈추고 그동안 오간 SQL을 돌려준다. */
    public static List<String> stop() {
        recording = false;
        synchronized (STATEMENTS) {
            return List.copyOf(STATEMENTS);
        }
    }

    @Override
    public String inspect(String sql) {
        if (recording) {
            STATEMENTS.add(sql);
        }
        return sql;
    }
}
