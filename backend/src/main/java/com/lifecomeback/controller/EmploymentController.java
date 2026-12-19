package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.CompanyService;
import com.lifecomeback.service.EmploymentService;
import com.lifecomeback.service.WorldQueryService;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employment")
@RequiredArgsConstructor
public class EmploymentController {

    private final EmploymentService employmentService;
    private final CompanyService companyService;
    private final WorldQueryService worldQueryService;

    public record ApplyReq(@NotNull Long companyId) {}
    public record AutoWorkReq(@NotNull Boolean enabled) {}

    @PostMapping("/apply")
    public ApiResponse<Dtos.MeView> apply(Authentication auth, @RequestBody ApplyReq req) {
        Long id = (Long) auth.getPrincipal();
        employmentService.apply(id, req.companyId());
        return ApiResponse.ok(worldQueryService.getMe(id));
    }

    @PostMapping("/quit")
    public ApiResponse<Dtos.MeView> quit(Authentication auth) {
        Long id = (Long) auth.getPrincipal();
        employmentService.quit(id);
        return ApiResponse.ok(worldQueryService.getMe(id));
    }

    @PutMapping("/auto-work")
    public ApiResponse<Dtos.MeView> autoWork(Authentication auth, @RequestBody AutoWorkReq req) {
        Long id = (Long) auth.getPrincipal();
        employmentService.setAutoWork(id, req.enabled());
        return ApiResponse.ok(worldQueryService.getMe(id));
    }

    @PostMapping("/work")
    public ApiResponse<Dtos.MeView> work(Authentication auth) {
        Long id = (Long) auth.getPrincipal();
        employmentService.workNow(id);
        return ApiResponse.ok(worldQueryService.getMe(id));
    }

    @PostMapping("/{employmentId}/fire")
    public ApiResponse<Void> fire(Authentication auth, @PathVariable Long employmentId) {
        companyService.fire((Long) auth.getPrincipal(), employmentId);
        return ApiResponse.ok();
    }
}