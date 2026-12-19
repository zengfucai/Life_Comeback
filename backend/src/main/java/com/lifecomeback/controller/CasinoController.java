package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.CasinoBet;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.CasinoService;
import com.lifecomeback.service.WorldQueryService;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/casino")
@RequiredArgsConstructor
public class CasinoController {

    private final CasinoService casinoService;
    private final WorldQueryService worldQueryService;

    public record BetReq(@NotNull Integer chips, Integer leverage, @NotNull String prediction) {}

    @PostMapping("/{casinoId}/bet")
    public ApiResponse<Dtos.CasinoBetView> bet(Authentication auth, @PathVariable Long casinoId,
                                               @RequestBody BetReq req) {
        int leverage = req.leverage() == null ? 1 : req.leverage();
        var prediction = com.lifecomeback.domain.enums.Prediction.valueOf(req.prediction().toUpperCase());
        CasinoBet bet = casinoService.bet((Long) auth.getPrincipal(), casinoId, req.chips(), leverage, prediction);
        return ApiResponse.ok(worldQueryService.toBetView(bet));
    }
}