package org.example.back.service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

public class AiRecipeDtos {

    @Getter
    @Setter
    public static class RegenerateRequest {
        @NotNull(message = "genId 不能为空")
        private Long genId;

        @NotNull(message = "currentRecipe 不能为空")
        @Valid
        private CurrentRecipeDTO currentRecipe;

        @NotBlank(message = "suggestion 不能为空")
        @Size(max = 500, message = "suggestion 长度不能超过 500")
        private String suggestion;
    }

    @Getter
    @Setter
    public static class CurrentRecipeDTO {
        private String name;
        private String summary;
        private String coverUrl;
        private Integer cookTime;
        private Integer categoryId;
        private Integer calories;

        private String nutritionJson;
        private NutritionDTO nutrition;

        private String ingredientsJson;
        private List<IngredientDTO> ingredients;

        private String stepsJson;
        private List<StepDTO> steps;

        private String tagsJson;
        private List<String> tags;
    }

    @Getter
    @Setter
    public static class NutritionDTO {
        private String calories;
        private String protein;
        private String fat;
        private String carbs;
        private String fiber;
        private String sodium;
    }

    @Getter
    @Setter
    public static class IngredientDTO {
        @NotBlank(message = "ingredient.name 不能为空")
        private String name;

        @NotBlank(message = "ingredient.amount 不能为空")
        private String amount;
    }

    @Getter
    @Setter
    public static class StepDTO {
        @NotNull(message = "step.stepNo 不能为空")
        private Integer stepNo;

        private String image;

        @NotBlank(message = "step.text 不能为空")
        private String text;
    }
}

