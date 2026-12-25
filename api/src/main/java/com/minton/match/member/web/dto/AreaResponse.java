package com.minton.match.member.web.dto;

import com.minton.match.common.reference.Area;

public record AreaResponse(String code, String name, String sido) {

    public static AreaResponse from(Area area) {
        return new AreaResponse(area.code(), area.areaName(), area.sido().label());
    }
}
