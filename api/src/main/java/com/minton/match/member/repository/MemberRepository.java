package com.minton.match.member.repository;

import com.minton.match.member.domain.Member;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /**
     * 회원을 찾으면서 그 행을 잠근다. 잠겨 있으면 기다리지 않고 바로 실패한다(`FOR UPDATE NOWAIT`).
     *
     * <p>이 회원이 올려 둔 글을 세거나 같은 글이 있는지 볼 때 먼저 부른다(D30, D35). MySQL의 기본 격리 수준
     * ({@code REPEATABLE READ})에서는 트랜잭션에서 처음 읽은 값이 계속 보이므로, 먼저 세고 나서 잠그면 동시에 들어온 두 요청이
     * 모두 같은 개수를 보고 통과한다.
     *
     * <p>기다리지 않는 이유는 갱신 토큰과 같다. MySQL의 기본 잠금 대기는 50초라, 기다리면 요청이 그만큼 매달린다. 바로 실패하고
     * {@link com.minton.match.common.support.ConcurrencyRetry}가 잠깐 뒤에 다시 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
    @Query("select m from Member m where m.id = :id")
    Optional<Member> findByIdForUpdate(@Param("id") Long id);

    /**
     * 나 말고 이 닉네임을 쓰는 회원이 있는지.
     *
     * <p>MySQL의 기본 콜레이션은 대소문자를 구분하지 않아, 자기 닉네임의 대소문자만 바꿀 때 자기 자신과 겹친다. 그래서 늘 자신을 뺀다.
     */
    boolean existsByNicknameAndIdNot(String nickname, Long memberId);
}
