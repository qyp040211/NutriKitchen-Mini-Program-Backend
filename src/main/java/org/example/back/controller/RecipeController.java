package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.domain.entity.Recipe;
import org.example.back.domain.entity.RecipeCategory;
import org.example.back.repository.RecipeRepository;
import org.example.back.service.RecipeService;
import org.example.back.util.AuthContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/recipes")
@RequiredArgsConstructor
@Validated
public class RecipeController {

    private static final Integer APPROVED_STATUS = 1;

    private final RecipeService recipeService;
    private final RecipeRepository recipeRepository;

    @PostMapping
    public Result<RecipeDto> create(HttpServletRequest request, @Valid @RequestBody SaveRecipeReq req) {
        Long userId = AuthContext.requireUserId(request);
        Recipe recipe = recipeService.create(
                userId,
                req.getName(),
                req.getSummary(),
                req.getCoverUrl(),
                req.getCookTime(),
                req.getCategoryId(),
                req.getCalories(),
                req.getNutritionJson(),
                req.getIngredientsJson(),
                req.getStepsJson(),
                req.getTagsJson()
        );
        return Result.ok(toDto(recipe));
    }

    @PutMapping("/{id}")
    public Result<RecipeDto> update(HttpServletRequest request, @PathVariable Long id, @Valid @RequestBody SaveRecipeReq req) {
        Long userId = AuthContext.requireUserId(request);
        Recipe recipe = recipeService.update(
                userId,
                id,
                req.getName(),
                req.getSummary(),
                req.getCoverUrl(),
                req.getCookTime(),
                req.getCategoryId(),
                req.getCalories(),
                req.getNutritionJson(),
                req.getIngredientsJson(),
                req.getStepsJson(),
                req.getTagsJson()
        );
        return Result.ok(toDto(recipe));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        recipeService.delete(userId, id);
        return Result.ok();
    }

    @GetMapping("/categories")
    public Result<List<RecipeCategoryDto>> categories() {
        return Result.ok(recipeService.listCategories().stream().map(this::toCategoryDto).toList());
    }

    @GetMapping("/{id}")
    public Result<RecipeDto> detail(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(toDto(recipeService.getById(id, userId)));
    }

    @GetMapping("/authors/{authorId}")
    public Result<List<RecipeDto>> listByAuthor(
            @PathVariable @Min(1) Long authorId,
            @RequestParam(required = false) @Min(1) Integer categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        PageRequest pageable = PageRequest.of(page, size);
        List<Recipe> recipes = (categoryId == null)
                ? recipeRepository.findByAuthorIdAndStatusOrderByCreatedAtDesc(authorId, APPROVED_STATUS, pageable)
                : recipeRepository.findByAuthorIdAndStatusAndCategoryIdOrderByCreatedAtDesc(authorId, APPROVED_STATUS, categoryId, pageable);
        return Result.ok(recipes.stream().map(this::toDto).toList());
    }

    @GetMapping("/me")
    public Result<List<RecipeDto>> myRecipes(
            HttpServletRequest request,
            @RequestParam(required = false) @Min(1) Integer categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(recipeService.myRecipes(userId, categoryId, page, size).stream().map(this::toDto).toList());
    }

    @PostMapping("/{id}/favorite")
    public Result<Void> favorite(HttpServletRequest request, @PathVariable Long id) {
        recipeService.favorite(AuthContext.requireUserId(request), id);
        return Result.ok();
    }

    @DeleteMapping("/{id}/favorite")
    public Result<Void> unfavorite(HttpServletRequest request, @PathVariable Long id) {
        recipeService.unfavorite(AuthContext.requireUserId(request), id);
        return Result.ok();
    }

    @GetMapping("/me/favorites")
    public Result<List<RecipeDto>> myFavorites(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(recipeService.myFavorites(userId, page, size).stream().map(this::toDto).toList());
    }

    private RecipeDto toDto(Recipe recipe) {
        return RecipeDto.builder()
                .id(recipe.getId())
                .authorId(recipe.getAuthorId())
                .name(recipe.getName())
                .summary(recipe.getSummary())
                .coverUrl(recipe.getCoverUrl())
                .cookTime(recipe.getCookTime())
                .categoryId(recipe.getCategoryId())
                .calories(recipe.getCalories())
                .nutritionJson(recipe.getNutritionJson())
                .ingredientsJson(recipe.getIngredientsJson())
                .stepsJson(recipe.getStepsJson())
                .tagsJson(recipe.getTagsJson())
                .status(recipe.getStatus())
                .statusReason(recipe.getStatusReason())
                .favoriteCount(recipe.getFavoriteCount())
                .createdAt(recipe.getCreatedAt())
                .updatedAt(recipe.getUpdatedAt())
                .build();
    }

    private RecipeCategoryDto toCategoryDto(RecipeCategory category) {
        return RecipeCategoryDto.builder()
                .id(category.getId())
                .name(category.getName())
                .icon(category.getIcon())
                .sortOrder(category.getSortOrder())
                .build();
    }

    @Getter
    @Setter
    public static class SaveRecipeReq {
        @NotBlank
        private String name;
        private String summary;
        private String coverUrl;
        @Min(0)
        private Integer cookTime;
        @NotNull
        @Min(1)
        private Integer categoryId;
        @Min(0)
        private Integer calories;
        private String nutritionJson;
        @NotBlank
        private String ingredientsJson;
        @NotBlank
        private String stepsJson;
        private String tagsJson;
    }

    @Getter
    @Builder
    public static class RecipeDto {
        private Long id;
        private Long authorId;
        private String name;
        private String summary;
        private String coverUrl;
        private Integer cookTime;
        private Integer categoryId;
        private Integer calories;
        private String nutritionJson;
        private String ingredientsJson;
        private String stepsJson;
        private String tagsJson;
        private Integer status;
        private String statusReason;
        private Integer favoriteCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Builder
    public static class RecipeCategoryDto {
        private Integer id;
        private String name;
        private String icon;
        private Integer sortOrder;
    }
}
