package org.example.back.controller;

import jakarta.validation.constraints.Min;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.domain.entity.Ingredient;
import org.example.back.domain.entity.IngredientCategory;
import org.example.back.repository.IngredientCategoryRepository;
import org.example.back.repository.IngredientRepository;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/ingredients")
@RequiredArgsConstructor
@Validated
public class IngredientController {

    private final IngredientRepository ingredientRepository;
    private final IngredientCategoryRepository ingredientCategoryRepository;

    @GetMapping
    public Result<List<IngredientDto>> list(@RequestParam(required = false) @Min(1) Integer categoryId) {
        List<Ingredient> list;
        if (categoryId == null) {
            list = ingredientRepository.findByStatusOrderByHitCountDescIdDesc(1);
        } else {
            list = ingredientRepository.findByCategoryIdAndStatusOrderByHitCountDescIdDesc(categoryId, 1);
        }
        return Result.ok(list.stream().map(this::toDto).toList());
    }

    @GetMapping("/categories")
    public Result<List<CategoryDto>> categories() {
        List<IngredientCategory> list = ingredientCategoryRepository.findByIsShowOrderBySortOrderAscIdAsc(1);
        return Result.ok(list.stream().map(this::toDto).toList());
    }

    private IngredientDto toDto(Ingredient i) {
        return IngredientDto.builder()
                .id(i.getId())
                .code(i.getCode())
                .name(i.getName())
                .categoryId(i.getCategoryId())
                .hitCount(i.getHitCount())
                .createdAt(i.getCreatedAt())
                .updatedAt(i.getUpdatedAt())
                .build();
    }

    private CategoryDto toDto(IngredientCategory c) {
        return CategoryDto.builder()
                .id(c.getId())
                .name(c.getName())
                .sortOrder(c.getSortOrder())
                .build();
    }

    @Getter
    @Builder
    public static class IngredientDto {
        private Long id;
        private String code;
        private String name;
        private Integer categoryId;
        private Integer hitCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Builder
    public static class CategoryDto {
        private Integer id;
        private String name;
        private Integer sortOrder;
    }
}
