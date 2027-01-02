package com.minton.match.meetup.web.dto;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.MatchType;
import com.minton.match.meetup.domain.MeetupType;
import com.minton.match.meetup.service.MeetupPolicy;
import com.minton.match.meetup.service.MeetupUpdateCommand;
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
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 모집 글 수정 (S11의 나머지). 보낸 항목만 바꾼다.
 *
 * <p>프로필 수정과 같은 방식으로 "보내지 않음"과 "{@code null}로 지움"을 가른다 — 지울 수 있는 항목은 상자에 담아 받고, record가 아니라
 * 일반 클래스로 둔다. record는 생성자로 만들어져서 보내지 않은 항목에도 상자가 생긴다.
 *
 * <p>{@code version}은 <b>필수</b>다. 상세에서 받은 값을 그대로 보내야 다른 기기에서 먼저 고친 글을 모르고 덮어쓰지 않는다
 * (web R9 ⑥).
 */
public class MeetupUpdateRequest {

    @NotNull(message = "모집 글을 다시 불러와 주세요") @Min(value = 0, message = "모집 글을 다시 불러와 주세요")
    private Integer version;

    private MeetupType type;

    private Instant startAt;

    private Instant endAt;

    @Pattern(regexp = "^[0-9]{5}$", message = "동네를 골라 주세요")
    private String areaCode;

    @Size(
            min = MeetupPolicy.PLACE_NAME_MIN_LENGTH,
            max = MeetupPolicy.PLACE_NAME_MAX_LENGTH,
            message = "장소는 2~30자로 적어 주세요")
    private String placeName;

    @Size(min = MeetupPolicy.MIN_SLOTS, max = MeetupPolicy.MAX_SLOTS, message = "급수 구간은 1~6개까지 정할 수 있어요")
    @Valid
    private List<@NotNull(message = "급수 구간을 다시 확인해 주세요") SlotRequest> slots;

    @Size(max = MeetupPolicy.MAX_SLOTS, message = "확보한 인원은 급수별로 한 번만 적어 주세요")
    @Valid
    private List<@NotNull(message = "확보한 인원을 다시 확인해 주세요") ReservedRequest> reservedMembers;

    private GenderCondition genderCondition;

    @Size(max = 4, message = "경기 종류를 다시 확인해 주세요")
    private List<@NotNull(message = "경기 종류를 다시 확인해 주세요") MatchType> matchTypes;

    @Valid
    private NullableFee feeWon;

    @Valid
    private NullableDescription description;

    /** {@code version} 말고 바꿀 항목을 하나도 보내지 않았는지. */
    public boolean isEmpty() {
        return type == null
                && startAt == null
                && endAt == null
                && areaCode == null
                && placeName == null
                && slots == null
                && reservedMembers == null
                && genderCondition == null
                && matchTypes == null
                && feeWon == null
                && description == null;
    }

    public MeetupUpdateCommand toCommand() {
        return new MeetupUpdateCommand(
                version,
                type,
                startAt,
                endAt,
                areaCode,
                placeName,
                slots == null
                        ? null
                        : slots.stream()
                                .map(slot -> new MeetupUpdateCommand.SlotCommand(
                                        slot.slotId(), slot.minSkillLevel(), slot.maxSkillLevel(), slot.capacity()))
                                .toList(),
                reservedMembers == null
                        ? null
                        : reservedMembers.stream()
                                .map(each -> new MeetupUpdateCommand.ReservedCommand(each.skillLevel(), each.count()))
                                .toList(),
                genderCondition,
                matchTypes == null ? null : toMatchTypes(),
                feeWon == null ? null : MeetupUpdateCommand.Optional.of(feeWon.value()),
                description == null ? null : MeetupUpdateCommand.Optional.of(description.value()));
    }

    private Set<MatchType> toMatchTypes() {
        return new LinkedHashSet<>(matchTypes);
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public void setType(MeetupType type) {
        this.type = type;
    }

    public void setStartAt(Instant startAt) {
        this.startAt = startAt;
    }

    public void setEndAt(Instant endAt) {
        this.endAt = endAt;
    }

    public void setAreaCode(String areaCode) {
        this.areaCode = areaCode;
    }

    /** 장소 이름은 받는 즉시 앞뒤 공백을 턴다. 검증과 저장, 같은 글인지 보는 것까지 다듬은 값으로 해야 한다 (D35). */
    public void setPlaceName(String placeName) {
        this.placeName = placeName == null ? null : placeName.strip();
    }

    public void setSlots(List<SlotRequest> slots) {
        this.slots = slots;
    }

    public void setReservedMembers(List<ReservedRequest> reservedMembers) {
        this.reservedMembers = reservedMembers;
    }

    public void setGenderCondition(GenderCondition genderCondition) {
        this.genderCondition = genderCondition;
    }

    public void setMatchTypes(List<MatchType> matchTypes) {
        this.matchTypes = matchTypes;
    }

    public void setFeeWon(NullableFee feeWon) {
        this.feeWon = feeWon;
    }

    public void setDescription(NullableDescription description) {
        this.description = description;
    }

    /**
     * 고칠 급수 구간 하나.
     *
     * @param slotId 없으면 새 구간이다 (app R10 ③)
     */
    public record SlotRequest(
            Long slotId,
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

    /** 참가비. {@code null}을 보내면 "적지 않음"으로 지운다 (D21). */
    @JsonDeserialize(using = NullableFee.Deserializer.class)
    public record NullableFee(
            @Min(value = 0, message = "참가비는 0원부터 적을 수 있어요")
                    @Max(value = MeetupPolicy.MAX_FEE_WON, message = "참가비는 10만 원까지 적을 수 있어요")
                    Integer value) {

        static class Deserializer extends ValueDeserializer<NullableFee> {

            @Override
            public NullableFee deserialize(JsonParser parser, DeserializationContext context) {
                return new NullableFee(context.readValue(parser, Integer.class));
            }

            /** JSON에 {@code null}이 들어와도 상자는 만든다. 그래야 "보내지 않음"과 구분된다. */
            @Override
            public Object getNullValue(DeserializationContext context) {
                return new NullableFee(null);
            }
        }
    }

    /** 설명. {@code null}이나 공백만 보내면 지운다 (D19). */
    @JsonDeserialize(using = NullableDescription.Deserializer.class)
    public record NullableDescription(
            @Size(max = MeetupPolicy.DESCRIPTION_MAX_LENGTH, message = "설명은 500자까지 적을 수 있어요") String value) {

        static class Deserializer extends ValueDeserializer<NullableDescription> {

            @Override
            public NullableDescription deserialize(JsonParser parser, DeserializationContext context) {
                return new NullableDescription(context.readValue(parser, String.class));
            }

            @Override
            public Object getNullValue(DeserializationContext context) {
                return new NullableDescription(null);
            }
        }
    }
}
