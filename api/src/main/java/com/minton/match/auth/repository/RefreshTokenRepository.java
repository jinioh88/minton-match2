package com.minton.match.auth.repository;

import com.minton.match.auth.domain.RefreshToken;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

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
