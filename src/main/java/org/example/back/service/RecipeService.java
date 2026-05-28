package org.example.back.service;

import org.example.back.domain.entity.Recipe;
import org.example.back.domain.entity.RecipeCategory;

import java.util.List;

public interface RecipeService {

    Recipe create(Long userId, String name, String summary, String coverUrl, Integer cookTime, Integer categoryId, Integer calories,
                  String nutritionJson, String ingredientsJson, String stepsJson, String tagsJson);

    Recipe update(Long userId, Long recipeId, String name, String summary, String coverUrl, Integer cookTime, Integer categoryId, Integer calories,
                  String nutritionJson, String ingredientsJson, String stepsJson, String tagsJson);

    void delete(Long userId, Long recipeId);

    Recipe getById(Long recipeId, Long currentUserId);

    List<Recipe> myRecipes(Long userId, Integer categoryId, int page, int size);

    List<RecipeCategory> listCategories();

    void favorite(Long userId, Long recipeId);

    void unfavorite(Long userId, Long recipeId);

    List<Recipe> myFavorites(Long userId, int page, int size);
}
