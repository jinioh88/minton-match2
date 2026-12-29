package com.minton.match.auth.repository;

import com.minton.match.auth.domain.RefreshToken;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * 토큰을 찾으면서 그 행을 잠근다.
     *
     * <p>잠그지 않고 읽은 뒤 지우면, 같은 토큰으로 동시에 들어온 요청들이 서로 다른 순서로 잠금을 잡아 교착 상태에 빠질 수 있다. 먼저 한 줄에서
     * 잠그면 한 번에 하나씩만 지나간다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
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

    void deleteAllByMemberId(Long memberId);
}
