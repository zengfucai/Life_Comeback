package com.lifecomeback.controller;

import com.lifecomeback.common.ApiResponse;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.AuthService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    public record RegisterReq(@NotBlank String username, @NotBlank String password, String displayName) {}
    public record LoginReq(@NotBlank String username, @NotBlank String password) {}

    @PostMapping("/register")
    public ApiResponse<Dtos.AuthResult> register(@RequestBody RegisterReq req) {
        return ApiResponse.ok(authService.register(req.username(), req.password(), req.displayName()));
    }

    @PostMapping("/login")
    public ApiResponse<Dtos.AuthResult> login(@RequestBody LoginReq req) {
        return ApiResponse.ok(authService.login(req.username(), req.password()));
    }
}