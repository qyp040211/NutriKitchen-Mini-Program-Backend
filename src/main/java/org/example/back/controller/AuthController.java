package org.example.back.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.controller.dto.DevLoginReq;
import org.example.back.controller.dto.DevLoginResp;
import org.example.back.service.AuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * 虚拟 openid 登录（开发阶段）
     * POST /api/auth/dev-login
     */
    @PostMapping("/dev-login")
    public Result<DevLoginResp> devLogin(@Valid @RequestBody DevLoginReq req) {
        DevLoginResp resp = authService.devLogin(req.getVirtualOpenid());
        return Result.ok(resp);
    }
}
