package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.domain.entity.Report;
import org.example.back.service.AdminService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Validated
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/audits")
    public Result<List<Object>> pendingAudits(
            HttpServletRequest request,
            @RequestParam(defaultValue = "BLOG") String type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        AuthContext.requireAdmin(request);
        return Result.ok(adminService.pendingAudits(type, page, size));
    }

    @PostMapping("/audits/{type}/{id}/approve")
    public Result<Void> approve(HttpServletRequest request, @PathVariable String type, @PathVariable Long id) {
        AuthContext.requireAdmin(request);
        adminService.approve(type, id, AuthContext.requireUserId(request));
        return Result.ok();
    }

    @PostMapping("/audits/{type}/{id}/reject")
    public Result<Void> reject(
            HttpServletRequest request,
            @PathVariable String type,
            @PathVariable Long id,
            @Valid @RequestBody HandleReq req
    ) {
        AuthContext.requireAdmin(request);
        adminService.reject(type, id, AuthContext.requireUserId(request), req.getNote());
        return Result.ok();
    }

    @PostMapping("/audits/{type}/{id}/hide")
    public Result<Void> hide(
            HttpServletRequest request,
            @PathVariable String type,
            @PathVariable Long id,
            @Valid @RequestBody HandleReq req
    ) {
        AuthContext.requireAdmin(request);
        adminService.hide(type, id, AuthContext.requireUserId(request), req.getNote());
        return Result.ok();
    }

    @GetMapping("/reports")
    public Result<List<Report>> pendingReports(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        AuthContext.requireAdmin(request);
        return Result.ok(adminService.pendingReports(page, size));
    }

    @PostMapping("/reports/{id}/resolve")
    public Result<Void> resolveReport(HttpServletRequest request, @PathVariable Long id, @Valid @RequestBody HandleReq req) {
        AuthContext.requireAdmin(request);
        adminService.resolveReport(id, AuthContext.requireUserId(request), req.getNote());
        return Result.ok();
    }

    @PostMapping("/reports/{id}/reject")
    public Result<Void> rejectReport(HttpServletRequest request, @PathVariable Long id, @Valid @RequestBody HandleReq req) {
        AuthContext.requireAdmin(request);
        adminService.rejectReport(id, AuthContext.requireUserId(request), req.getNote());
        return Result.ok();
    }

    @Getter
    @Setter
    public static class HandleReq {
        private String note;
    }
}
