package com.minton.match.auth.repository;

import com.minton.match.auth.domain.RefreshToken;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * 토큰을 찾으면서 그 행을 잠근다. 잠겨 있으면 **기다리지 않고 바로 실패한다**(`FOR UPDATE NOWAIT`).
     *
     * <p>잠그지 않고 읽은 뒤 지우면, 같은 토큰으로 동시에 들어온 요청들이 서로 다른 순서로 잠금을 잡아 교착 상태에 빠질 수 있다. 먼저 한 줄에서
     * 잠그면 한 번에 하나씩만 지나간다.
     *
     * <p>기다리지 않는 이유가 중요하다. MySQL의 기본 잠금 대기 시간은 50초다. 그냥 기다리면 요청 하나가 50초씩 매달리고, 다시 하는 횟수만큼
     * 곱해진다. 이 행을 누가 잡고 있다는 것은 같은 토큰을 지금 쓰고 있다는 뜻이므로 기다릴 이유가 없다. 바로 실패하고 잠깐 뒤에 다시 보면
     * 상대가 끝낸 결과를 보게 된다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
    @Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /**
     * 토큰을 한 번에 지우고 지운 개수를 돌려준다.
     *
     * <p>먼저 읽고 지우면 두 요청이 같은 행을 함께 들고 있다가 둘 다 지우려 해 오류가 난다. 데이터베이스에서 한 번에 지우면 먼저 온 쪽만 1을
     * 받고 나머지는 0을 받는다.
     */
    @Modifying(clearAutomatically = true)
    @Query("delete from RefreshToken t where t.tokenHash = :tokenHash")
    int deleteByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * 그 회원의 갱신 토큰을 모두 지운다. <b>조건으로 한 번에 지운다.</b>
     *
     * <p>이름으로 만들어지는 {@code deleteAllBy...}는 행을 읽은 뒤 하나씩 지워, <b>로그아웃 두 번이 겹치면
     * 한쪽이 통째로 되돌려진다.</b> 그러면 갱신 토큰이 계속 쓰인다 (2027-01-02에 공통 세션이 찾음).
     *
     * @return 지운 수. 0이어도 성공이다
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from RefreshToken t where t.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
