package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.domain.entity.AiRecipeGen;
import org.example.back.domain.entity.Recipe;
import org.example.back.service.AiRecipeService;
import org.example.back.service.dto.AiRecipeDtos;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/recipes")
@RequiredArgsConstructor
@Validated
public class AiRecipeController {

    private final AiRecipeService aiRecipeService;

    @PostMapping("/generate")
    public Result<GenerateResponse> generate(HttpServletRequest request, @Valid @RequestBody GenerateRequest req) {
        Long userId = AuthContext.requireUserId(request);
        AiRecipeGen gen = aiRecipeService.generateDraft(
                userId,
                req.getIngredients(),
                req.getPreferences(),
                req.getMethod(),
                req.getConstraints(),
                req.getServings()
        );
        return Result.ok(GenerateResponse.builder()
                .genId(gen.getId())
                .recipeDraftJson(gen.getDraftJson())
                .build());
    }

    @PostMapping("/generate-async")
    public Result<AsyncSubmitResponse> generateAsync(HttpServletRequest request, @Valid @RequestBody GenerateRequest req) {
        Long userId = AuthContext.requireUserId(request);
        AiRecipeGen gen = aiRecipeService.submitGenerateAsync(
                userId,
                req.getIngredients(),
                req.getPreferences(),
                req.getMethod(),
                req.getConstraints(),
                req.getServings()
        );
        String message = gen.getStatus() != null && gen.getStatus() == 1 ? "命中缓存" : "已加入生成队列";
        return Result.ok(AsyncSubmitResponse.builder()
                .genId(gen.getId())
                .status(gen.getStatus())
                .message(message)
                .build());
    }

    @GetMapping("/{genId}/status")
    public Result<GenStatusResponse> status(HttpServletRequest request, @PathVariable Long genId) {
        Long userId = AuthContext.requireUserId(request);
        AiRecipeService.AiRecipeGenStatus status = aiRecipeService.getGenStatus(userId, genId);
        return Result.ok(GenStatusResponse.builder()
                .status(status.status())
                .draftJson(status.draftJson())
                .errorMessage(status.errorMessage())
                .build());
    }

    @PostMapping("/regenerate")
    public Result<AsyncSubmitResponse> regenerate(HttpServletRequest request, @Valid @RequestBody AiRecipeDtos.RegenerateRequest req) {
        Long userId = AuthContext.requireUserId(request);
        AiRecipeGen gen = aiRecipeService.submitRegenerateAsync(userId, req.getGenId(), req.getCurrentRecipe(), req.getSuggestion());
        return Result.ok(AsyncSubmitResponse.builder()
                .genId(gen.getId())
                .status(gen.getStatus())
                .message("已加入生成队列")
                .build());
    }

    @PostMapping("/{genId}/save")
    public Result<SaveResponse> save(HttpServletRequest request, @PathVariable Long genId, @RequestBody(required = false) SaveRequest req) {
        Long userId = AuthContext.requireUserId(request);
        SaveRequest safeReq = (req == null ? new SaveRequest() : req);
        Recipe recipe = aiRecipeService.saveGenerated(
                userId,
                genId,
                safeReq.getName(),
                safeReq.getSummary(),
                safeReq.getCoverUrl(),
                safeReq.getCookTime(),
                safeReq.getCategoryId(),
                safeReq.getCalories(),
                safeReq.getNutritionJson(),
                safeReq.getIngredientsJson(),
                safeReq.getStepsJson(),
                safeReq.getTagsJson()
        );
        return Result.ok(SaveResponse.builder().recipeId(recipe.getId()).build());
    }

    @Getter
    @Setter
    public static class GenerateRequest {
        @NotBlank(message = "ingredients 不能为空")
        @Size(max = 200, message = "ingredients 长度不能超过 200")
        private String ingredients;

        @Size(max = 500, message = "preferences 长度不能超过 500")
        private String preferences;

        @Size(max = 200, message = "method 长度不能超过 200")
        private String method;

        @Size(max = 500, message = "constraints 长度不能超过 500")
        private String constraints;

        @Min(value = 1, message = "servings 范围 1-10")
        @Max(value = 10, message = "servings 范围 1-10")
        private Integer servings;
    }

    @Getter
    @Setter
    public static class SaveRequest {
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
    }

    @Getter
    @Builder
    public static class GenerateResponse {
        private Long genId;
        private String recipeDraftJson;
    }

    @Getter
    @Builder
    public static class AsyncSubmitResponse {
        private Long genId;
        private Integer status;
        private String message;
    }

    @Getter
    @Builder
    public static class GenStatusResponse {
        private Integer status;
        private String draftJson;
        private String errorMessage;
    }

    @Getter
    @Builder
    public static class SaveResponse {
        private Long recipeId;
    }
}
