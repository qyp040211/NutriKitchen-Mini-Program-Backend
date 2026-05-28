package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.domain.es.BlogDoc;
import org.example.back.service.BlogSearchService;
import org.example.back.service.SearchLogService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/blog/search")
@RequiredArgsConstructor
@Validated
public class BlogSearchController {

    private final BlogSearchService blogSearchService;
    private final SearchLogService searchLogService;

    @GetMapping
    public Result<List<BlogDoc>> search(
            HttpServletRequest request,
            @RequestParam @NotBlank String keyword,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        List<BlogDoc> list = blogSearchService.search(keyword, categoryId, page, size);
        searchLogService.recordSearch(AuthContext.requireUserId(request), keyword, 1);
        return Result.ok(list);
    }

    @PostMapping("/rebuild")
    public Result<RebuildResp> rebuild(HttpServletRequest request) {
        AuthContext.requireAdmin(request);
        return Result.ok(RebuildResp.builder().synced(blogSearchService.rebuildPublishedBlogs()).build());
    }

    @Getter
    @Builder
    public static class RebuildResp {
        private Long synced;
    }
}
