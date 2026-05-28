package org.example.back.controller;

import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.domain.entity.HotSearch;
import org.example.back.repository.HotSearchRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/hot-search")
@RequiredArgsConstructor
public class HotSearchController {

    private final HotSearchRepository hotSearchRepository;

    @GetMapping
    public Result<List<HotSearchDto>> list() {
        List<HotSearch> list = hotSearchRepository.findByStatusOrderBySortOrderAscIdAsc(1);
        return Result.ok(list.stream().map(this::toDto).toList());
    }

    private HotSearchDto toDto(HotSearch row) {
        return HotSearchDto.builder()
                .id(row.getId())
                .keyword(row.getKeyword())
                .sortOrder(row.getSortOrder())
                .hitCount(row.getHitCount())
                .createdAt(row.getCreatedAt())
                .updatedAt(row.getUpdatedAt())
                .build();
    }

    @Getter
    @Builder
    public static class HotSearchDto {
        private Long id;
        private String keyword;
        private Integer sortOrder;
        private Integer hitCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }
}
