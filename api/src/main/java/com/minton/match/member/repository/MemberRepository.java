package com.minton.match.member.repository;

import com.minton.match.member.domain.Member;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /**
     * 나 말고 이 닉네임을 쓰는 회원이 있는지.
     *
     * <p>MySQL의 기본 콜레이션은 대소문자를 구분하지 않아, 자기 닉네임의 대소문자만 바꿀 때 자기 자신과 겹친다. 그래서 늘 자신을 뺀다.
     */
    boolean existsByNicknameAndIdNot(String nickname, Long memberId);
}
