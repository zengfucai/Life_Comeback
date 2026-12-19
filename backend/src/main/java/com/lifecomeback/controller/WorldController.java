package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.common.BusinessException;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.scheduler.GameTickJob;
import com.lifecomeback.service.SettlementService;
import com.lifecomeback.service.WorldQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/world")
@RequiredArgsConstructor
public class WorldController {

    private final WorldQueryService worldQueryService;
    private final SettlementService settlementService;
    private final GameProperties props;

    @GetMapping
    public ApiResponse<Dtos.WorldView> world() {
        return ApiResponse.ok(worldQueryService.getWorld());
    }

    @GetMapping("/leaderboard")
    public ApiResponse<List<Dtos.LeaderboardEntry>> leaderboard(@RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.ok(worldQueryService.leaderboard(limit));
    }

    @GetMapping("/ledger")
    public ApiResponse<List<Dtos.LedgerView>> globalLedger(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(worldQueryService.globalRecentLedger(limit));
    }

    /** 仅开发/测试环境开启：手动推进一个游戏日（game.dev-actions-enabled=true） */
    @PostMapping("/tick")
    public ApiResponse<SettlementService.TickResult> manualTick() {
        if (!props.isDevActionsEnabled()) {
            throw new BusinessException(403, "该接口未开启");
        }
        return ApiResponse.ok(settlementService.tick());
    }
}