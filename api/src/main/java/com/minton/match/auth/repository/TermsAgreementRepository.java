package com.minton.match.auth.repository;

import com.minton.match.auth.domain.TermsAgreement;
import com.minton.match.auth.domain.TermsType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TermsAgreementRepository extends JpaRepository<TermsAgreement, Long> {

    /** 가장 최근 동의. 문서가 바뀌면 같은 종류가 여러 번 쌓인다. */
    Optional<TermsAgreement> findFirstByMemberIdAndTypeOrderByAgreedAtDescIdDesc(Long memberId, TermsType type);
}
