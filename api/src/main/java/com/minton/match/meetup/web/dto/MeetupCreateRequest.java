package com.minton.match.meetup.web.dto;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.MeetupType;
import com.minton.match.meetup.service.MeetupCreateCommand;
import com.minton.match.meetup.service.MeetupPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 모집 글 올리기 (S03).
 *
 * <p>값의 한도는 {@link MeetupPolicy}에 모아 두었다. 일시와 구간 겹침처럼 값 하나만 봐서는 알 수 없는 것은 서비스에서 확인한다.
 *
 * <p><b>장소 이름과 설명은 받는 즉시 앞뒤 공백을 턴다.</b> 검증과 저장, 같은 글인지 보는 것까지 모두 다듬은 값으로 해야 한다.
 * 휴대전화 자동 완성은 끝에 공백을 자주 붙이는데, 다듬기 전의 값으로 같은 글인지 보면 {@code "체육관"}과
 * {@code "체육관 "}이 다른 글이 되어 중복 막기(D35)가 뚫린다. 공백만 보낸 경우도 다듬은 뒤에 길이를 재야 걸러진다.
 */
public record MeetupCreateRequest(
        @NotNull(message = "유형을 골라 주세요") MeetupType type,
        @NotNull(message = "시작 시각을 골라 주세요") Instant startAt,
        @NotNull(message = "종료 시각을 골라 주세요") Instant endAt,
        @NotNull(message = "동네를 골라 주세요") @Pattern(regexp = "^[0-9]{5}$", message = "동네를 골라 주세요")
                String areaCode,
        @NotNull(message = "장소를 적어 주세요")
                @Size(
                        min = MeetupPolicy.PLACE_NAME_MIN_LENGTH,
                        max = MeetupPolicy.PLACE_NAME_MAX_LENGTH,
                        message = "장소는 2~30자로 적어 주세요")
                String placeName,
        @NotNull(message = "급수 구간을 정해 주세요")
                @Size(
                        min = MeetupPolicy.MIN_SLOTS,
                        max = MeetupPolicy.MAX_SLOTS,
                        message = "급수 구간은 1~6개까지 정할 수 있어요")
                @Valid
                List<@NotNull(message = "급수 구간을 다시 확인해 주세요") SlotRequest> slots,
        @Size(max = MeetupPolicy.MAX_SLOTS, message = "확보한 인원은 급수별로 한 번만 적어 주세요") @Valid
                List<@NotNull(message = "확보한 인원을 다시 확인해 주세요") ReservedRequest> reservedMembers,
        GenderCondition genderCondition,
        @Size(max = 4, message = "경기 종류를 다시 확인해 주세요")
                List<@NotNull(message = "경기 종류를 다시 확인해 주세요") MatchType> matchTypes,
        @Min(value = 0, message = "참가비는 0원부터 적을 수 있어요")
                @Max(value = MeetupPolicy.MAX_FEE_WON, message = "참가비는 10만 원까지 적을 수 있어요")
                Integer feeWon,
        @Size(max = MeetupPolicy.DESCRIPTION_MAX_LENGTH, message = "설명은 500자까지 적을 수 있어요")
                String description) {

    public MeetupCreateRequest {
        placeName = strip(placeName);
        description = blankToNull(strip(description));
    }

    private static String strip(String text) {
        return text == null ? null : text.strip();
    }

    private static String blankToNull(String text) {
        return text == null || text.isEmpty() ? null : text;
    }

    /** 급수 구간 하나. */
    public record SlotRequest(
            @NotNull(message = "구간의 가장 낮은 급수를 골라 주세요") SkillLevel minSkillLevel,
            @NotNull(message = "구간의 가장 높은 급수를 골라 주세요") SkillLevel maxSkillLevel,
            @NotNull(message = "모집 인원을 적어 주세요")
                    @Min(value = MeetupPolicy.MIN_CAPACITY, message = "구간마다 1명 이상 모아야 해요")
                    @Max(value = MeetupPolicy.MAX_CAPACITY, message = "한 구간에 20명까지 모을 수 있어요")
                    Integer capacity) {}

    /** 이미 확보한 인원 (B9). */
    public record ReservedRequest(
            @NotNull(message = "급수를 골라 주세요") SkillLevel skillLevel,
            @NotNull(message = "인원을 적어 주세요")
                    @Min(value = MeetupPolicy.MIN_RESERVED, message = "1명 이상 적어 주세요")
                    @Max(value = MeetupPolicy.MAX_RESERVED, message = "30명까지 적을 수 있어요")
                    Integer count) {}

    public MeetupCreateCommand toCommand() {
        return new MeetupCreateCommand(
                type,
                startAt,
                endAt,
                areaCode,
                placeName,
                slots.stream()
                        .map(slot -> new MeetupCreateCommand.SlotCommand(
                                slot.minSkillLevel(), slot.maxSkillLevel(), slot.capacity()))
                        .toList(),
                reservedMembers == null
                        ? List.of()
                        : reservedMembers.stream()
                                .map(reserved -> new MeetupCreateCommand.ReservedCommand(
                                        reserved.skillLevel(), reserved.count()))
                                .toList(),
                genderCondition,
                toMatchTypes(),
                feeWon,
                description);
    }

    private Set<MatchType> toMatchTypes() {
        return matchTypes == null ? Set.of() : new LinkedHashSet<>(matchTypes);
    }
}
