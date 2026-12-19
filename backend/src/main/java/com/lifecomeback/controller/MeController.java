package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.enums.NeedType;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.PreferenceService;
import com.lifecomeback.service.WorldQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

    private final WorldQueryService worldQueryService;
    private final PreferenceService preferenceService;

    public record ConsumptionPrefReq(NeedType needType, Long companyId) {}

    @GetMapping
    public ApiResponse<Dtos.MeView> me(Authentication auth) {
        return ApiResponse.ok(worldQueryService.getMe((Long) auth.getPrincipal()));
    }

    @PutMapping("/consumption")
    public ApiResponse<Dtos.MeView> setConsumption(Authentication auth, @RequestBody ConsumptionPrefReq req) {
        Long id = (Long) auth.getPrincipal();
        preferenceService.setPreference(id, req.needType(), req.companyId());
        return ApiResponse.ok(worldQueryService.getMe(id));
    }
}