package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.ShareholderProposal;
import com.lifecomeback.domain.enums.ProposalType;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.GovernanceService;
import com.lifecomeback.service.WorldQueryService;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** 股东会：提案、投票、查询 */
@RestController
@RequestMapping("/api/governance")
@RequiredArgsConstructor
public class GovernanceController {

    private final GovernanceService governanceService;
    private final WorldQueryService worldQueryService;

    public record ProposalReq(@NotNull Long companyId, @NotNull ProposalType type, BigDecimal paramValue, String paramText) {}
    public record VoteReq(@NotNull Boolean support) {}

    @GetMapping("/proposals")
    public ApiResponse<List<Dtos.ProposalView>> proposals(Authentication auth, @RequestParam(required = false) Long companyId) {
        return ApiResponse.ok(worldQueryService.listProposals(companyId, (Long) auth.getPrincipal()));
    }

    @PostMapping("/proposals")
    public ApiResponse<Dtos.ProposalView> create(Authentication auth, @RequestBody ProposalReq req) {
        Long uid = (Long) auth.getPrincipal();
        ShareholderProposal p = governanceService.createProposal(uid, req.companyId(), req.type(),
                req.paramValue(), req.paramText());
        return ApiResponse.ok(worldQueryService.toProposalView(p, uid));
    }

    @PostMapping("/proposals/{id}/vote")
    public ApiResponse<Dtos.ProposalView> vote(Authentication auth, @PathVariable Long id, @RequestBody VoteReq req) {
        Long uid = (Long) auth.getPrincipal();
        ShareholderProposal p = governanceService.vote(uid, id, req.support());
        return ApiResponse.ok(worldQueryService.toProposalView(p, uid));
    }
}
