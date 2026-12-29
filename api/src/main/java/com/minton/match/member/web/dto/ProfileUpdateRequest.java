package com.minton.match.member.web.dto;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.service.ProfileUpdateCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 프로필 수정. 보낸 항목만 바꾼다.
 *
 * <p>선택 항목은 {@code null}을 보내 지울 수 있다. "보내지 않음"과 "null로 지움"을 구분해야 해서 두 가지를 썼다.
 *
 * <ul>
 *   <li>지울 수 있는 항목은 상자({@link NullableMonths}, {@link NullableIntroduction})에 담아 받는다. 보내지 않으면 상자가
 *       {@code null}, {@code null}을 보내면 상자 안이 {@code null}이다.
 *   <li>record가 아니라 일반 클래스로 둔다. record는 생성자로 만들어지는데, 그러면 보내지 않은 항목에도 상자가 생겨 구분할 수 없다.
 * </ul>
 */
public class ProfileUpdateRequest {

    @Size(min = 2, max = 12, message = "닉네임은 2~12자로 적어 주세요")
    private String nickname;

    private Gender gender;

    private SkillLevel skillLevel;

    @Size(min = 1, max = 3, message = "동네는 1곳에서 3곳까지 고를 수 있어요")
    private List<String> areaCodes;

    @Valid
    private NullableMonths careerMonths;

    @Valid
    private NullableMonths lessonMonths;

    @Valid
    private NullableIntroduction introduction;

    /** 선택 정보를 적을 때만 보낸다. 이미 동의한 적이 있으면 보내지 않아도 된다. */
    @Valid
    private OptionalInfoConsentRequest optionalInfoConsent;

    /** 적어도 하나는 보내야 한다. */
    public boolean isEmpty() {
        return nickname == null
                && gender == null
                && skillLevel == null
                && areaCodes == null
                && careerMonths == null
                && lessonMonths == null
                && introduction == null;
    }

    public ProfileUpdateCommand toCommand() {
        return new ProfileUpdateCommand(
                nickname,
                gender,
                skillLevel,
                areaCodes,
                careerMonths == null ? null : ProfileUpdateCommand.Optional.of(careerMonths.value()),
                lessonMonths == null ? null : ProfileUpdateCommand.Optional.of(lessonMonths.value()),
                introduction == null ? null : ProfileUpdateCommand.Optional.of(introduction.value()),
                optionalInfoConsent == null ? null : optionalInfoConsent.version());
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public void setGender(Gender gender) {
        this.gender = gender;
    }

    public void setSkillLevel(SkillLevel skillLevel) {
        this.skillLevel = skillLevel;
    }

    public void setAreaCodes(List<String> areaCodes) {
        this.areaCodes = areaCodes;
    }

    public void setCareerMonths(NullableMonths careerMonths) {
        this.careerMonths = careerMonths;
    }

    public void setLessonMonths(NullableMonths lessonMonths) {
        this.lessonMonths = lessonMonths;
    }

    public void setIntroduction(NullableIntroduction introduction) {
        this.introduction = introduction;
    }

    public void setOptionalInfoConsent(OptionalInfoConsentRequest optionalInfoConsent) {
        this.optionalInfoConsent = optionalInfoConsent;
    }

    /** 구력과 레슨 기간(개월). {@code null}을 보내면 지운다. */
    @JsonDeserialize(using = NullableMonths.Deserializer.class)
    public record NullableMonths(
            @Min(value = 0, message = "기간을 다시 확인해 주세요") @Max(value = 720, message = "기간을 다시 확인해 주세요")
                    Integer value) {

        /** JSON에 {@code null}이 들어와도 상자는 만든다. 그래야 "보내지 않음"과 구분된다. */
        static class Deserializer extends ValueDeserializer<NullableMonths> {

            @Override
            public NullableMonths deserialize(JsonParser parser, DeserializationContext context) {
                return new NullableMonths(context.readValue(parser, Integer.class));
            }

            @Override
            public Object getNullValue(DeserializationContext context) {
                return new NullableMonths(null);
            }
        }
    }

    /** 소개. {@code null}을 보내면 지운다. */
    @JsonDeserialize(using = NullableIntroduction.Deserializer.class)
    public record NullableIntroduction(@Size(max = 300, message = "소개는 300자까지 쓸 수 있어요") String value) {

        static class Deserializer extends ValueDeserializer<NullableIntroduction> {

            @Override
            public NullableIntroduction deserialize(JsonParser parser, DeserializationContext context) {
                return new NullableIntroduction(context.readValue(parser, String.class));
            }

            @Override
            public Object getNullValue(DeserializationContext context) {
                return new NullableIntroduction(null);
            }
        }
    }
}
