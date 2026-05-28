package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Blog;
import org.example.back.domain.entity.Recipe;
import org.example.back.domain.entity.RecipeCategory;
import org.example.back.domain.entity.RecipeFavorite;
import org.example.back.repository.BlogRepository;
import org.example.back.repository.RecipeCategoryRepository;
import org.example.back.repository.RecipeFavoriteRepository;
import org.example.back.repository.RecipeRepository;
import org.example.back.service.BlogSearchService;
import org.example.back.service.IngredientHitService;
import org.example.back.service.RecipeService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecipeServiceImpl implements RecipeService {

    private static final Pattern JSON_OBJECT_PATTERN = Pattern.compile("\\{[^{}]*}");
    private static final Pattern INGREDIENT_NAME_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern INGREDIENT_AMOUNT_PATTERN = Pattern.compile("\"amount\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern STEP_NO_PATTERN = Pattern.compile("\"stepNo\"\\s*:\\s*(\\d+)");
    private static final Pattern STEP_TEXT_PATTERN = Pattern.compile("\"text\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern STEP_IMAGE_STRING_PATTERN = Pattern.compile("\"image\"\\s*:\\s*\"\\s*([^\"]*)\\s*\"");
    private static final Pattern STEP_IMAGE_NULL_PATTERN = Pattern.compile("\"image\"\\s*:\\s*null");

    private final RecipeRepository recipeRepository;
    private final RecipeCategoryRepository recipeCategoryRepository;
    private final RecipeFavoriteRepository recipeFavoriteRepository;
    private final IngredientHitService ingredientHitService;
    private final BlogRepository blogRepository;
    private final BlogSearchService blogSearchService;

    @Override
    @Transactional
    public Recipe create(Long userId, String name, String summary, String coverUrl, Integer cookTime, Integer categoryId, Integer calories,
                         String nutritionJson, String ingredientsJson, String stepsJson, String tagsJson) {
        String normalizedIngredientsJson = normalizeIngredientsJson(ingredientsJson);
        Recipe recipe = new Recipe();
        recipe.setAuthorId(userId);
        recipe.setName(name);
        recipe.setSummary(summary);
        recipe.setCoverUrl(coverUrl);
        recipe.setCookTime(cookTime);
        recipe.setCategoryId(resolveCategoryId(categoryId));
        recipe.setCalories(calories);
        recipe.setNutritionJson(nutritionJson);
        recipe.setIngredientsJson(normalizedIngredientsJson);
        recipe.setStepsJson(normalizeStepsJson(stepsJson));
        recipe.setTagsJson(tagsJson);
        recipe.setStatus(0);
        Recipe saved = recipeRepository.save(recipe);
        ingredientHitService.batchIncrementFromJson(normalizedIngredientsJson);
        return saved;
    }

    @Override
    @Transactional
    public Recipe update(Long userId, Long recipeId, String name, String summary, String coverUrl, Integer cookTime, Integer categoryId, Integer calories,
                         String nutritionJson, String ingredientsJson, String stepsJson, String tagsJson) {
        Recipe recipe = getById(recipeId, userId);
        if (!recipe.getAuthorId().equals(userId)) {
            throw new BizException(ResultCode.AUTH_FORBIDDEN);
        }
        recipe.setName(name);
        recipe.setSummary(summary);
        recipe.setCoverUrl(coverUrl);
        recipe.setCookTime(cookTime);
        recipe.setCategoryId(resolveCategoryId(categoryId));
        recipe.setCalories(calories);
        recipe.setNutritionJson(nutritionJson);
        recipe.setIngredientsJson(normalizeIngredientsJson(ingredientsJson));
        recipe.setStepsJson(normalizeStepsJson(stepsJson));
        recipe.setTagsJson(tagsJson);
        recipe.setStatus(0);
        Recipe saved = recipeRepository.save(recipe);
        unpublishBlogsByRecipeId(recipeId, "关联食谱已修改，blog 已下架");
        return saved;
    }

    @Override
    @Transactional
    public void delete(Long userId, Long recipeId) {
        Recipe recipe = recipeRepository.findById(recipeId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "食谱不存在"));
        if (!recipe.getAuthorId().equals(userId)) {
            throw new BizException(ResultCode.AUTH_FORBIDDEN);
        }
        unpublishBlogsByRecipeId(recipeId, "关联食谱已删除，blog 已下架");
        recipe.setStatus(3);
        recipe.setStatusReason("已删除");
        recipeRepository.save(recipe);
    }

    @Override
    @Transactional(readOnly = true)
    public Recipe getById(Long recipeId, Long currentUserId) {
        Recipe recipe = recipeRepository.findById(recipeId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "食谱不存在"));
        if (recipe.getStatus() != 1 && (currentUserId == null || !currentUserId.equals(recipe.getAuthorId()))) {
            throw new BizException(ResultCode.NOT_FOUND, "食谱不可见");
        }
        return recipe;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Recipe> myRecipes(Long userId, Integer categoryId, int page, int size) {
        if (categoryId != null) {
            return recipeRepository.findByAuthorIdAndCategoryIdOrderByCreatedAtDesc(userId, categoryId, PageRequest.of(page, size));
        }
        return recipeRepository.findByAuthorIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipeCategory> listCategories() {
        return recipeCategoryRepository.findByIsShowOrderBySortOrderAscIdAsc(1);
    }

    @Override
    @Transactional
    public void favorite(Long userId, Long recipeId) {
        Recipe recipe = recipeRepository.findById(recipeId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "食谱不存在"));
        if (recipeFavoriteRepository.findByRecipeIdAndUserId(recipeId, userId).isPresent()) {
            return;
        }
        RecipeFavorite favorite = new RecipeFavorite();
        favorite.setRecipeId(recipeId);
        favorite.setUserId(userId);
        try {
            recipeFavoriteRepository.save(favorite);
        } catch (DataIntegrityViolationException ignored) {
            return;
        }
        recipe.setFavoriteCount(recipe.getFavoriteCount() + 1);
        recipeRepository.save(recipe);
    }

    @Override
    @Transactional
    public void unfavorite(Long userId, Long recipeId) {
        recipeFavoriteRepository.findByRecipeIdAndUserId(recipeId, userId).ifPresent(favorite -> {
            recipeFavoriteRepository.delete(favorite);
            recipeRepository.findById(recipeId).ifPresent(recipe -> {
                recipe.setFavoriteCount(Math.max(0, recipe.getFavoriteCount() - 1));
                recipeRepository.save(recipe);
            });
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<Recipe> myFavorites(Long userId, int page, int size) {
        List<RecipeFavorite> favorites = recipeFavoriteRepository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
        if (favorites.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> recipeIds = favorites.stream().map(RecipeFavorite::getRecipeId).toList();
        Map<Long, Recipe> map = recipeRepository.findAllById(recipeIds)
                .stream()
                .collect(Collectors.toMap(Recipe::getId, Function.identity()));
        return recipeIds.stream().map(map::get).filter(r -> r != null).toList();
    }

    private void unpublishBlogsByRecipeId(Long recipeId, String reason) {
        if (recipeId == null) {
            return;
        }
        List<Blog> blogs = blogRepository.findByRecipeId(recipeId);
        if (blogs.isEmpty()) {
            return;
        }
        for (Blog blog : blogs) {
            blog.setStatus(3);
            blog.setStatusReason(reason);
        }
        blogRepository.saveAll(blogs);
        for (Blog blog : blogs) {
            blogSearchService.sync(blog);
        }
    }

    private Integer resolveCategoryId(Integer categoryId) {
        if (categoryId != null) {
            return recipeCategoryRepository.findByIdAndIsShow(categoryId, 1)
                    .map(RecipeCategory::getId)
                    .orElseThrow(() -> new BizException(ResultCode.PARAM_ERROR, "食谱分类不存在或不可用"));
        }
        return recipeCategoryRepository.findFirstByIsShowOrderBySortOrderAscIdAsc(1)
                .map(RecipeCategory::getId)
                .orElseThrow(() -> new BizException(ResultCode.PARAM_ERROR, "未配置可用食谱分类"));
    }

    private String normalizeStepsJson(String stepsJson) {
        if (stepsJson == null || stepsJson.trim().isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR, "stepsJson 不能为空");
        }
        String normalized = stepsJson.trim();
        if (!normalized.startsWith("[") || !normalized.endsWith("]")) {
            throw new BizException(ResultCode.PARAM_ERROR, "stepsJson 必须是数组格式");
        }
        if (!normalized.contains("\"stepNo\"") || !normalized.contains("\"text\"")) {
            throw new BizException(ResultCode.PARAM_ERROR, "stepsJson 必须包含 stepNo 和 text 字段");
        }
        normalized = normalized.replace("`", "");
        Pattern imagePattern = Pattern.compile("\"image\"\\s*:\\s*\"\\s*([^\"]*)\\s*\"");
        Matcher imageMatcher = imagePattern.matcher(normalized);
        StringBuffer sb = new StringBuffer();
        int objectCount = 0;
        Matcher objectMatcher = JSON_OBJECT_PATTERN.matcher(normalized);
        while (objectMatcher.find()) {
            objectCount++;
            String stepObj = objectMatcher.group();
            Matcher stepNoMatcher = STEP_NO_PATTERN.matcher(stepObj);
            if (!stepNoMatcher.find()) {
                throw new BizException(ResultCode.PARAM_ERROR, "steps_json 每个步骤必须包含 stepNo");
            }
            int stepNo = Integer.parseInt(stepNoMatcher.group(1));
            if (stepNo <= 0) {
                throw new BizException(ResultCode.PARAM_ERROR, "steps_json.stepNo 必须大于 0");
            }
            Matcher textMatcher = STEP_TEXT_PATTERN.matcher(stepObj);
            if (!textMatcher.find() || textMatcher.group(1) == null || textMatcher.group(1).trim().isEmpty()) {
                throw new BizException(ResultCode.PARAM_ERROR, "steps_json 每个步骤必须包含非空 text");
            }
            Matcher imageStringMatcher = STEP_IMAGE_STRING_PATTERN.matcher(stepObj);
            Matcher imageNullMatcher = STEP_IMAGE_NULL_PATTERN.matcher(stepObj);
            if (!imageStringMatcher.find() && !imageNullMatcher.find()) {
                throw new BizException(ResultCode.PARAM_ERROR, "steps_json 每个步骤必须包含 image 字段");
            }
        }
        if (objectCount == 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "steps_json 不能为空数组");
        }
        while (imageMatcher.find()) {
            String image = imageMatcher.group(1) == null ? "" : imageMatcher.group(1).trim();
            if (image.isEmpty()) {
                imageMatcher.appendReplacement(sb, "\"image\":null");
                continue;
            }
            imageMatcher.appendReplacement(sb, Matcher.quoteReplacement("\"image\":\"" + image + "\""));
        }
        imageMatcher.appendTail(sb);
        normalized = sb.toString();
        return normalized;
    }

    private String normalizeIngredientsJson(String ingredientsJson) {
        if (ingredientsJson == null || ingredientsJson.trim().isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR, "ingredientsJson 不能为空");
        }
        String normalized = ingredientsJson.trim();
        if (!normalized.startsWith("[") || !normalized.endsWith("]")) {
            throw new BizException(ResultCode.PARAM_ERROR, "ingredients_json 必须是数组格式");
        }
        int objectCount = 0;
        Matcher objectMatcher = JSON_OBJECT_PATTERN.matcher(normalized);
        while (objectMatcher.find()) {
            objectCount++;
            String ingredientObj = objectMatcher.group();
            Matcher nameMatcher = INGREDIENT_NAME_PATTERN.matcher(ingredientObj);
            if (!nameMatcher.find() || nameMatcher.group(1) == null || nameMatcher.group(1).trim().isEmpty()) {
                throw new BizException(ResultCode.PARAM_ERROR, "ingredients_json 每项必须包含非空 name");
            }
            Matcher amountMatcher = INGREDIENT_AMOUNT_PATTERN.matcher(ingredientObj);
            if (!amountMatcher.find() || amountMatcher.group(1) == null || amountMatcher.group(1).trim().isEmpty()) {
                throw new BizException(ResultCode.PARAM_ERROR, "ingredients_json 每项必须包含非空 amount");
            }
        }
        if (objectCount == 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "ingredients_json 不能为空数组");
        }
        return normalized;
    }

}
