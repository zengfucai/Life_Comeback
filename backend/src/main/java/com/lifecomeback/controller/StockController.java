package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.Company;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.StockService;
import com.lifecomeback.service.WorldQueryService;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** 股票市场 / 股权交易接口 */
@RestController
@RequestMapping("/api/stocks")
@RequiredArgsConstructor
public class StockController {

    private final StockService stockService;
    private final WorldQueryService worldQueryService;

    public record TradeReq(@NotNull BigDecimal shares) {}

    @GetMapping
    public ApiResponse<List<Dtos.CompanyView>> market(Authentication auth) {
        return ApiResponse.ok(worldQueryService.stockMarket((Long) auth.getPrincipal()));
    }

    @GetMapping("/{companyId}/holders")
    public ApiResponse<List<Dtos.ShareHoldingView>> holders(@PathVariable Long companyId) {
        return ApiResponse.ok(worldQueryService.holders(companyId));
    }

    @PostMapping("/{companyId}/buy")
    public ApiResponse<Dtos.MeView> buy(Authentication auth, @PathVariable Long companyId, @RequestBody TradeReq req) {
        Long uid = (Long) auth.getPrincipal();
        stockService.buyShares(uid, companyId, req.shares());
        return ApiResponse.ok(worldQueryService.getMe(uid));
    }

    @PostMapping("/{companyId}/sell")
    public ApiResponse<Dtos.MeView> sell(Authentication auth, @PathVariable Long companyId, @RequestBody TradeReq req) {
        Long uid = (Long) auth.getPrincipal();
        stockService.sellShares(uid, companyId, req.shares());
        return ApiResponse.ok(worldQueryService.getMe(uid));
    }

    @PostMapping("/{companyId}/issue")
    public ApiResponse<Dtos.CompanyView> issue(Authentication auth, @PathVariable Long companyId, @RequestBody TradeReq req) {
        Long uid = (Long) auth.getPrincipal();
        if (!stockService.isControlling(uid, companyId)) throw new com.lifecomeback.common.BusinessException("只有控股股东（持股 ≥50%）可以增发股份");
        Company c = stockService.issueSharesInternal(companyId, req.shares());
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }

    @PostMapping("/{companyId}/list")
    public ApiResponse<Dtos.CompanyView> list(Authentication auth, @PathVariable Long companyId) {
        Long uid = (Long) auth.getPrincipal();
        Company c = stockService.setListed(uid, companyId, true);
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }

    @PostMapping("/{companyId}/delist")
    public ApiResponse<Dtos.CompanyView> delist(Authentication auth, @PathVariable Long companyId) {
        Long uid = (Long) auth.getPrincipal();
        Company c = stockService.setListed(uid, companyId, false);
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }

    public record ConvertReq(@NotNull String companyType) {}

    @PostMapping("/{companyId}/convert")
    public ApiResponse<Dtos.CompanyView> convert(Authentication auth, @PathVariable Long companyId,
                                                 @RequestBody ConvertReq req) {
        Long uid = (Long) auth.getPrincipal();
        Company c = stockService.convertType(uid, companyId, com.lifecomeback.domain.enums.CompanyType.valueOf(req.companyType()));
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }
}
