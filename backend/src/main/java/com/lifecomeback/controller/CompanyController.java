package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.enums.CompanyType;
import com.lifecomeback.domain.enums.Industry;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.CompanyService;
import com.lifecomeback.service.WorldQueryService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/companies")
@RequiredArgsConstructor
public class CompanyController {

    private final CompanyService companyService;
    private final WorldQueryService worldQueryService;

    public record CreateCompanyReq(@NotBlank String name, @NotNull Industry industry, @NotNull BigDecimal price,
                                   @NotNull BigDecimal dailySalary, @NotNull Integer maxEmployees,
                                   BigDecimal chipDenomination, BigDecimal initialCapital,
                                   CompanyType companyType, BigDecimal ceoDailySalary,
                                   BigDecimal dividendRate, BigDecimal totalShares) {}
    public record UpdateCompanyReq(BigDecimal price, BigDecimal dailySalary, Integer maxEmployees,
                                   BigDecimal chipDenomination, BigDecimal ceoDailySalary, BigDecimal dividendRate) {}
    public record HireReq(Integer count) {}
    public record InjectReq(@NotNull BigDecimal amount) {}
    public record AcquireReq(@NotNull BigDecimal price) {}

    @GetMapping
    public ApiResponse<List<Dtos.CompanyView>> list(Authentication auth, @RequestParam(required = false) Industry industry) {
        Long viewer = auth == null ? null : (Long) auth.getPrincipal();
        return ApiResponse.ok(worldQueryService.listCompanies(industry, viewer));
    }

    @GetMapping("/{id}")
    public ApiResponse<Dtos.CompanyDetail> detail(Authentication auth, @PathVariable Long id) {
        Long viewer = auth == null ? null : (Long) auth.getPrincipal();
        return ApiResponse.ok(worldQueryService.companyDetail(id, viewer));
    }

    @PostMapping
    public ApiResponse<Dtos.CompanyView> create(Authentication auth, @RequestBody CreateCompanyReq req) {
        Long uid = (Long) auth.getPrincipal();
        Company c = companyService.createCompany(uid, req.name(), req.industry(),
                req.price(), req.dailySalary(), req.maxEmployees(), req.chipDenomination(), req.initialCapital(),
                req.companyType(), req.ceoDailySalary(), req.dividendRate(), req.totalShares());
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }

    @PutMapping("/{id}")
    public ApiResponse<Dtos.CompanyView> update(Authentication auth, @PathVariable Long id,
                                                @RequestBody UpdateCompanyReq req) {
        Long uid = (Long) auth.getPrincipal();
        Company c = companyService.updateCompany(uid, id, req.price(),
                req.dailySalary(), req.maxEmployees(), req.chipDenomination(),
                req.ceoDailySalary(), req.dividendRate());
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }

    @PostMapping("/{id}/hire")
    public ApiResponse<Integer> hire(Authentication auth, @PathVariable Long id, @RequestBody HireReq req) {
        int count = req.count() == null ? 1 : req.count();
        return ApiResponse.ok(companyService.hire((Long) auth.getPrincipal(), id, count));
    }

    @PostMapping("/{id}/inject")
    public ApiResponse<Dtos.CompanyView> inject(Authentication auth, @PathVariable Long id,
                                                @RequestBody InjectReq req) {
        Long uid = (Long) auth.getPrincipal();
        Company c = companyService.injectCapital(uid, id, req.amount());
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }

    @PostMapping("/{id}/acquire")
    public ApiResponse<Dtos.CompanyView> acquire(Authentication auth, @PathVariable Long id,
                                                 @RequestBody AcquireReq req) {
        Long uid = (Long) auth.getPrincipal();
        Company c = companyService.acquireCompany(uid, id, req.price());
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }
}
