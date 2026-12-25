package com.minton.match.auth.repository;

import com.minton.match.auth.domain.SocialAccount;
import com.minton.match.auth.domain.SocialProvider;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, Long> {

    Optional<SocialAccount> findByProviderAndProviderUserId(SocialProvider provider, String providerUserId);

    List<SocialAccount> findAllByMemberId(Long memberId);
}
