package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.domain.enums.PropertyStatus;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.CompanyService;
import com.lifecomeback.service.PropertyService;
import com.lifecomeback.service.WorldQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PropertyController {

    private final PropertyService propertyService;
    private final CompanyService companyService;
    private final WorldQueryService worldQueryService;

    @GetMapping("/properties")
    public ApiResponse<List<Dtos.PropertyView>> list(@RequestParam(required = false) PropertyStatus status) {
        return ApiResponse.ok(worldQueryService.listProperties(status));
    }

    @PostMapping("/properties/{id}/buy")
    public ApiResponse<Dtos.MeView> buy(Authentication auth, @PathVariable Long id) {
        Long accountId = (Long) auth.getPrincipal();
        propertyService.buyProperty(accountId, id);
        return ApiResponse.ok(worldQueryService.getMe(accountId));
    }

    @PostMapping("/properties/{id}/rent")
    public ApiResponse<Dtos.MeView> rent(Authentication auth, @PathVariable Long id) {
        Long accountId = (Long) auth.getPrincipal();
        propertyService.rentProperty(accountId, id);
        return ApiResponse.ok(worldQueryService.getMe(accountId));
    }

    @PostMapping("/properties/leave-rental")
    public ApiResponse<Dtos.MeView> leaveRental(Authentication auth) {
        Long accountId = (Long) auth.getPrincipal();
        propertyService.leaveRental(accountId);
        return ApiResponse.ok(worldQueryService.getMe(accountId));
    }

    @PostMapping("/assets/car/buy")
    public ApiResponse<Dtos.MeView> buyCar(Authentication auth) {
        Long accountId = (Long) auth.getPrincipal();
        companyService.buyCar(accountId);
        return ApiResponse.ok(worldQueryService.getMe(accountId));
    }
}