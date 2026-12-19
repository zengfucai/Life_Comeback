package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.CompanyGroup;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.GroupService;
import com.lifecomeback.service.StockService;
import com.lifecomeback.service.WorldQueryService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** 集团母公司：成立/解散、成员管理、资金池划转、吸收合并 */
@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;
    private final StockService stockService;
    private final WorldQueryService worldQueryService;

    public record FormReq(@NotBlank String name, @NotNull List<Long> companyIds) {}
    public record CompanyReq(@NotNull Long companyId) {}
    public record TransferReq(@NotNull Long fromCompanyId, @NotNull Long toCompanyId, @NotNull BigDecimal amount) {}
    public record MergeReq(@NotNull Long acquirerId, @NotNull Long targetId) {}

    @GetMapping
    public ApiResponse<List<Dtos.GroupView>> list(Authentication auth) {
        return ApiResponse.ok(worldQueryService.listGroups((Long) auth.getPrincipal()));
    }

    @PostMapping
    public ApiResponse<Dtos.GroupView> form(Authentication auth, @RequestBody FormReq req) {
        Long uid = (Long) auth.getPrincipal();
        CompanyGroup g = groupService.formGroup(uid, req.name(), req.companyIds());
        return ApiResponse.ok(worldQueryService.toGroupView(g, uid));
    }

    @PostMapping("/{id}/add")
    public ApiResponse<Dtos.GroupView> add(Authentication auth, @PathVariable Long id, @RequestBody CompanyReq req) {
        Long uid = (Long) auth.getPrincipal();
        CompanyGroup g = groupService.addCompany(uid, id, req.companyId());
        return ApiResponse.ok(worldQueryService.toGroupView(g, uid));
    }

    @PostMapping("/{id}/remove")
    public ApiResponse<Dtos.GroupView> remove(Authentication auth, @PathVariable Long id, @RequestBody CompanyReq req) {
        Long uid = (Long) auth.getPrincipal();
        groupService.removeCompany(uid, id, req.companyId());
        return ApiResponse.ok(worldQueryService.toGroupView(groupService.requireExisting(id), uid));
    }

    @PostMapping("/{id}/transfer")
    public ApiResponse<Dtos.GroupView> transfer(Authentication auth, @PathVariable Long id, @RequestBody TransferReq req) {
        Long uid = (Long) auth.getPrincipal();
        groupService.transferWithinGroup(uid, id, req.fromCompanyId(), req.toCompanyId(), req.amount());
        return ApiResponse.ok(worldQueryService.toGroupView(groupService.requireExisting(id), uid));
    }

    @PostMapping("/{id}/dissolve")
    public ApiResponse<Void> dissolve(Authentication auth, @PathVariable Long id) {
        groupService.dissolveGroup((Long) auth.getPrincipal(), id);
        return ApiResponse.ok();
    }

    @PostMapping("/merge")
    public ApiResponse<Dtos.CompanyView> merge(Authentication auth, @RequestBody MergeReq req) {
        Long uid = (Long) auth.getPrincipal();
        Company c = stockService.mergeCompanies(uid, req.acquirerId(), req.targetId());
        return ApiResponse.ok(worldQueryService.toCompanyView(c, uid));
    }
}
