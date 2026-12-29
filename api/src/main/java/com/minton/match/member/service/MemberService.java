package com.minton.match.member.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.reference.Area;
import com.minton.match.member.domain.Member;
import com.minton.match.member.domain.MemberStatus;
import com.minton.match.member.error.MemberErrorCode;
import com.minton.match.member.repository.MemberRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 프로필 입력과 수정 (S02). */
@Service
public class MemberService {

    /** `Member`의 닉네임 유니크 제약 이름. */
    private static final String NICKNAME_CONSTRAINT = "uk_member_nickname";

    private final MemberRepository memberRepository;
    private final NicknamePolicy nicknamePolicy;
    private final Clock clock;

    public MemberService(MemberRepository memberRepository, NicknamePolicy nicknamePolicy, Clock clock) {
        this.memberRepository = memberRepository;
        this.nicknamePolicy = nicknamePolicy;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Member get(Long memberId) {
        return memberRepository
                .findById(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    /** 가입을 마무리한다. 필수 항목이 모두 있어야 상태가 {@code ACTIVE}가 된다. */
    @Transactional
    public Member completeProfile(Long memberId, ProfileCommand command) {
        Member member = get(memberId);
        if (member.status() == MemberStatus.ACTIVE) {
            throw new BusinessException(MemberErrorCode.PROFILE_ALREADY_COMPLETED);
        }
        checkNickname(command.nickname(), memberId);

        member.completeProfile(
                command.nickname(),
                command.gender(),
                command.skillLevel(),
                toAreas(command.areaCodes()),
                command.careerMonths(),
                command.lessonMonths(),
                normalize(command.introduction()));
        return flush(member);
    }

    /** 보낸 항목만 바꾼다. 급수를 바꾸면 바꾼 시각을 남긴다(A7). */
    @Transactional
    public Member updateProfile(Long memberId, ProfileUpdateCommand command) {
        Member member = get(memberId);

        if (command.nickname() != null && !command.nickname().equals(member.nickname())) {
            checkNickname(command.nickname(), memberId);
            member.changeNickname(command.nickname());
        }
        if (command.gender() != null) {
            member.changeGender(command.gender());
        }
        if (command.skillLevel() != null) {
            member.changeSkillLevel(command.skillLevel(), clock.instant());
        }
        if (command.areaCodes() != null) {
            member.changeAreas(toAreas(command.areaCodes()));
        }
        if (command.careerMonths() != null) {
            member.changeCareerMonths(command.careerMonths().value());
        }
        if (command.lessonMonths() != null) {
            member.changeLessonMonths(command.lessonMonths().value());
        }
        if (command.introduction() != null) {
            member.changeIntroduction(normalize(command.introduction().value()));
        }
        return flush(member);
    }

    /**
     * 닉네임을 쓸 수 있는지.
     *
     * <p>지금 자기가 쓰는 닉네임은 쓸 수 있는 것으로 본다. 대소문자만 바꾸는 경우가 있다.
     */
    @Transactional(readOnly = true)
    public NicknameAvailability checkAvailability(String nickname, Long memberId) {
        if (!nicknamePolicy.isValid(nickname)) {
            return NicknameAvailability.INVALID_FORMAT;
        }
        return memberRepository.existsByNicknameAndIdNot(nickname, memberId)
                ? NicknameAvailability.DUPLICATED
                : NicknameAvailability.AVAILABLE;
    }

    private void checkNickname(String nickname, Long memberId) {
        if (!nicknamePolicy.isValid(nickname)) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "닉네임 형식이 맞지 않음");
        }
        if (memberRepository.existsByNicknameAndIdNot(nickname, memberId)) {
            throw new BusinessException(MemberErrorCode.NICKNAME_DUPLICATED);
        }
    }

    /**
     * 닉네임 유니크 제약에 걸리면 코드로 바꿔 돌려준다. 확인과 저장 사이에 선점될 수 있다.
     *
     * <p>다른 제약 위반까지 닉네임 중복으로 바꾸면 진짜 원인이 가려지므로, 닉네임 제약일 때만 바꾸고 나머지는 그대로 올려보낸다.
     */
    private Member flush(Member member) {
        try {
            memberRepository.flush();
        } catch (DataIntegrityViolationException e) {
            if (isNicknameConstraint(e)) {
                throw new BusinessException(MemberErrorCode.NICKNAME_DUPLICATED, e.getMessage());
            }
            throw e;
        }
        return member;
    }

    private boolean isNicknameConstraint(DataIntegrityViolationException e) {
        Throwable cause = e.getCause();
        if (cause instanceof ConstraintViolationException violation) {
            String name = violation.getConstraintName();
            return name != null && name.toLowerCase(Locale.ROOT).contains(NICKNAME_CONSTRAINT);
        }
        String message = e.getMessage();
        return message != null && message.toLowerCase(Locale.ROOT).contains(NICKNAME_CONSTRAINT);
    }

    private List<Area> toAreas(List<String> codes) {
        List<Area> areas = new ArrayList<>(codes.size());
        for (String code : codes) {
            areas.add(Area.findByCode(code)
                    .orElseThrow(() -> new BusinessException(MemberErrorCode.AREA_NOT_FOUND, code)));
        }
        return areas;
    }

    private String normalize(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 닉네임을 쓸 수 있는지. */
    public enum NicknameAvailability {
        AVAILABLE,
        DUPLICATED,
        INVALID_FORMAT
    }
}
