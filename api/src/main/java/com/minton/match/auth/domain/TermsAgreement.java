package com.minton.match.auth.domain;

import com.minton.match.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * 약관 동의 기록.
 *
 * <p>문서가 바뀌면 새 판으로 다시 받으므로, 같은 회원이 같은 종류를 여러 번 가질 수 있다.
 */
@Entity
@Table(name = "terms_agreement")
public class TermsAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TermsType type;

    @Column(nullable = false, length = 20)
    private String version;

    @Column(name = "agreed_at", nullable = false)
    private Instant agreedAt;

    protected TermsAgreement() {}

    private TermsAgreement(Member member, TermsType type, String version, Instant agreedAt) {
        this.member = member;
        this.type = type;
        this.version = version;
        this.agreedAt = agreedAt;
    }

    public static TermsAgreement agree(Member member, TermsType type, String version, Instant now) {
        return new TermsAgreement(member, type, version, now);
    }

    public Long id() {
        return id;
    }

    public TermsType type() {
        return type;
    }

    public String version() {
        return version;
    }

    public Instant agreedAt() {
        return agreedAt;
    }
}
