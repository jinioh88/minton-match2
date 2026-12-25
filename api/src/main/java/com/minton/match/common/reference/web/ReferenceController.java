package com.minton.match.common.reference.web;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.reference.Area;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 앱이 화면에 쓰는 고정 목록. 비회원도 볼 수 있다. */
@Tag(name = "reference", description = "급수와 동네처럼 앱이 화면에 쓰는 고정 목록")
@RestController
@RequestMapping("/api/v1")
public class ReferenceController {

    @Operation(summary = "급수와 설명", description = "급수를 모르는 사람이 고를 수 있도록 설명을 함께 돌려준다(A3).")
    @GetMapping("/skill-levels")
    public List<SkillLevelResponse> skillLevels() {
        return java.util.Arrays.stream(SkillLevel.values())
                .map(level -> new SkillLevelResponse(
                        level, level.order(), level.label(), SkillLevelDescriptions.of(level)))
                .toList();
    }

    @Operation(summary = "고를 수 있는 동네", description = "서울 전역과 고양시 세 구만 들어간다(B2).")
    @GetMapping("/areas")
    public List<AreaGroupResponse> areas() {
        Map<Area.Sido, List<AreaGroupResponse.AreaItem>> grouped = new LinkedHashMap<>();
        for (Area area : Area.allOrdered()) {
            grouped.computeIfAbsent(area.sido(), key -> new ArrayList<>())
                    .add(new AreaGroupResponse.AreaItem(area.code(), area.areaName()));
        }
        return grouped.entrySet().stream()
                .map(entry -> new AreaGroupResponse(entry.getKey().label(), entry.getValue()))
                .toList();
    }

    /**
     * @param order 낮을수록 낮은 급수. 1~5
     * @param label 화면에 쓰는 이름
     * @param description 급수를 고를 때 보여주는 설명
     */
    public record SkillLevelResponse(SkillLevel level, int order, String label, String description) {}

    public record AreaGroupResponse(String sido, List<AreaItem> areas) {

        public record AreaItem(String code, String name) {}
    }
}
