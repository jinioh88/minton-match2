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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * 회원에 연결된 로그인 수단(A8).
 *
 * <p>이메일은 받지 않고 제공사의 회원 번호로만 구분한다. 같은 (제공사, 회원 번호)는 하나뿐이다.
 */
@Entity
@Table(
        name = "social_account",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_social_account_provider_user",
                        columnNames = {"provider", "provider_user_id"}))
public class SocialAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SocialProvider provider;

    /** 제공사가 주는 회원 번호. 제공사마다 형식이 달라 문자열로 둔다. */
    @Column(name = "provider_user_id", nullable = false, length = 100)
    private String providerUserId;

    @Column(name = "linked_at", nullable = false)
    private Instant linkedAt;

    protected SocialAccount() {}

    private SocialAccount(Member member, SocialProvider provider, String providerUserId, Instant linkedAt) {
        this.member = member;
        this.provider = provider;
        this.providerUserId = providerUserId;
        this.linkedAt = linkedAt;
    }

    public static SocialAccount link(Member member, SocialProvider provider, String providerUserId, Instant now) {
        return new SocialAccount(member, provider, providerUserId, now);
    }

    public Long id() {
        return id;
    }

    public Member member() {
        return member;
    }

    public SocialProvider provider() {
        return provider;
    }

    public String providerUserId() {
        return providerUserId;
    }
}
