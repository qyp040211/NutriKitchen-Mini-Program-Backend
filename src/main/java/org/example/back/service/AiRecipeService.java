package org.example.back.service;

import org.example.back.domain.entity.AiRecipeGen;
import org.example.back.domain.entity.Recipe;
import org.example.back.service.dto.AiRecipeDtos;

public interface AiRecipeService {

    AiRecipeGen generateDraft(Long userId, String ingredients, String preferences, String method, String constraints, Integer servings);

    AiRecipeGen regenerateDraft(Long userId, Long genId, AiRecipeDtos.CurrentRecipeDTO currentRecipe, String suggestion);

    AiRecipeGen submitGenerateAsync(Long userId, String ingredients, String preferences, String method, String constraints, Integer servings);

    AiRecipeGenStatus getGenStatus(Long userId, Long genId);

    AiRecipeGen submitRegenerateAsync(Long userId, Long genId, AiRecipeDtos.CurrentRecipeDTO currentRecipe, String suggestion);

    Recipe saveGenerated(Long userId, Long genId, String name, String summary, String coverUrl, Integer cookTime, Integer categoryId, Integer calories,
                         String nutritionJson, String ingredientsJson, String stepsJson, String tagsJson);

    record AiRecipeGenStatus(Integer status, String draftJson, String errorMessage) {
    }
}
