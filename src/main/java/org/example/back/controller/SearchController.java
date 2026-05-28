package org.example.back.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.service.SearchService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
@Validated
public class SearchController {

    private final SearchService searchService;

    @GetMapping
    public Result<SearchResp> search(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "blog") String type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        List<?> items = searchService.search(q, type, page, size);
        return Result.ok(SearchResp.builder().items(items).page(page).size(size).build());
    }

    @Getter
    @Builder
    public static class SearchResp {
        private List<?> items;
        private Integer page;
        private Integer size;
    }
}
