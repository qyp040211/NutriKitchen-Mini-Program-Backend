package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.service.SearchLogService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
@Validated
public class SearchLogController {

    private final SearchLogService searchLogService;

    @PostMapping("/log")
    public Result<Void> log(HttpServletRequest request, @Valid @RequestBody LogReq req) {
        Long userId = AuthContext.requireUserId(request);
        searchLogService.recordSearch(userId, req.getKeyword(), req.getSource());
        return Result.ok();
    }

    @Getter
    @Setter
    public static class LogReq {
        @NotBlank
        private String keyword;

        @Min(1)
        @Max(2)
        private Integer source = 1;
    }
}
