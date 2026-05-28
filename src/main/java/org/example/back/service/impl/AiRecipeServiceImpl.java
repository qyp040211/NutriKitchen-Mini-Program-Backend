package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.AiRecipeGen;
import org.example.back.domain.entity.Recipe;
import org.example.back.domain.entity.RecipeCategory;
import org.example.back.repository.AiRecipeGenRepository;
import org.example.back.repository.RecipeCategoryRepository;
import org.example.back.repository.RecipeRepository;
import org.example.back.service.AiImageService;
import org.example.back.service.IngredientHitService;
import org.example.back.service.AiRecipeService;
import org.example.back.service.DeepSeekClient;
import org.example.back.service.dto.AiRecipeDtos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AiRecipeServiceImpl implements AiRecipeService {

    private static final Pattern JSON_OBJECT_PATTERN = Pattern.compile("\\{[^{}]*}");
    private static final Pattern INGREDIENT_NAME_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern INGREDIENT_AMOUNT_PATTERN = Pattern.compile("\"amount\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern STEP_NO_PATTERN = Pattern.compile("\"stepNo\"\\s*:\\s*(\\d+)");
    private static final Pattern STEP_TEXT_PATTERN = Pattern.compile("\"text\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern STEP_IMAGE_STRING_PATTERN = Pattern.compile("\"image\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern STEP_IMAGE_NULL_PATTERN = Pattern.compile("\"image\"\\s*:\\s*null");
    private static final Pattern NULL_VALUE_PATTERN = Pattern.compile(":\\s*null");

    private static final Pattern NAME_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern SUMMARY_PATTERN = Pattern.compile("\"summary\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern COVER_URL_PATTERN = Pattern.compile("\"coverUrl\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern COVER_URL_REPLACE_PATTERN = Pattern.compile("(\"coverUrl\"\\s*:\\s*\")((?:\\\\.|[^\"\\\\])*)(\")", Pattern.DOTALL);
    private static final Pattern COOK_TIME_PATTERN = Pattern.compile("\"cookTime\"\\s*:\\s*(\\d+)");
    private static final Pattern CATEGORY_ID_PATTERN = Pattern.compile("\"categoryId\"\\s*:\\s*(\\d+)");
    private static final Pattern CALORIES_PATTERN = Pattern.compile("\"calories\"\\s*:\\s*(\\d+)");
    private static final Pattern NUTRITION_JSON_PATTERN = Pattern.compile("\"nutritionJson\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern INGREDIENTS_JSON_PATTERN = Pattern.compile("\"ingredientsJson\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern STEPS_JSON_PATTERN = Pattern.compile("\"stepsJson\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern TAGS_JSON_PATTERN = Pattern.compile("\"tagsJson\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);

    private static final String GEN_QUEUE_KEY = "gen:queue";
    private static final String GEN_RATE_KEY_PREFIX = "gen:rate:";
    private static final String GEN_CACHE_KEY_PREFIX = "gen:cache:";
    private static final String GEN_LOCK_KEY_PREFIX = "gen:lock:";

    private static final Duration GEN_RATE_TTL = Duration.ofSeconds(30);
    private static final Duration GEN_CACHE_TTL = Duration.ofHours(1);
    private static final Duration GEN_LOCK_TTL = Duration.ofSeconds(300);

    private final AiRecipeGenRepository aiRecipeGenRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeCategoryRepository recipeCategoryRepository;
    private final DeepSeekClient deepSeekClient;
    private final AiImageService aiImageService;
    private final IngredientHitService ingredientHitService;
    private final StringRedisTemplate stringRedisTemplate;

    @Value("${deepseek.model:deepseek-chat}")
    private String defaultModel;

    @Value("${app.sensitive-words:}")
    private String sensitiveWords;

    @Value("${app.ai.rate-limit.per-minute:8}")
    private int perMinuteLimit;

    @Value("${app.ai.image.enabled:false}")
    private boolean aiImageEnabled;

    @Value("${app.ai.image.fail-soft:true}")
    private boolean aiImageFailSoft;

    private final SlidingWindowRateLimiter rateLimiter = new SlidingWindowRateLimiter();

    @Override
    @Transactional
    public AiRecipeGen generateDraft(Long userId, String ingredients, String preferences, String method, String constraints, Integer servings) {
        if (!rateLimiter.tryAcquire(userId, Math.max(1, perMinuteLimit))) {
            throw new BizException(ResultCode.RATE_LIMITED);
        }
        ensureNoSensitive(preferences);
        ensureNoSensitive(constraints);

        int safeServings = (servings == null ? 1 : servings);
        AiRecipeGen gen = new AiRecipeGen();
        gen.setUserId(userId);
        gen.setModel(defaultModel);
        gen.setRequestJson(buildRequestJson(Map.of(
                "ingredients", ingredients,
                "preferences", Optional.ofNullable(preferences).orElse(""),
                "method", Optional.ofNullable(method).orElse(""),
                "constraints", Optional.ofNullable(constraints).orElse(""),
                "servings", String.valueOf(safeServings)
        )));
        gen.setStatus(0);
        gen.setVersion(0);
        gen = aiRecipeGenRepository.save(gen);

        String prompt = buildGeneratePrompt(ingredients, preferences, method, constraints, safeServings);
        gen.setPrompt(prompt);
        aiRecipeGenRepository.save(gen);

        try {
            String draftJson = deepSeekClient.generateRecipeDraftJson(gen.getModel(), prompt);
            validateDraftJson(draftJson);
            String finalDraftJson = draftJson;
            if (aiImageEnabled) {
                try {
                    String coverUrl = aiImageService.generateCover(userId, draftJson, null, null, null, null).coverUrl();
                    if (coverUrl != null && !coverUrl.isBlank()) {
                        finalDraftJson = injectCoverUrl(draftJson, coverUrl);
                    }
                } catch (BizException e) {
                    if (!aiImageFailSoft) {
                        throw e;
                    }
                } catch (Exception e) {
                    if (!aiImageFailSoft) {
                        throw new BizException(ResultCode.SERVER_ERROR, "封面图生成失败");
                    }
                }
            }
            gen.setDraftJson(finalDraftJson);
            gen.setStatus(1);
            gen.setErrorMessage(null);
            gen.setVersion(1);
            AiRecipeGen saved = aiRecipeGenRepository.save(gen);
            return saved;
        } catch (BizException e) {
            gen.setStatus(2);
            gen.setErrorMessage(truncate(e.getMessage(), 500));
            aiRecipeGenRepository.save(gen);
            throw e;
        } catch (Exception e) {
            gen.setStatus(2);
            gen.setErrorMessage(truncate("生成失败", 500));
            aiRecipeGenRepository.save(gen);
            throw new BizException(ResultCode.SERVER_ERROR, "生成失败");
        }
    }

    @Override
    @Transactional
    public AiRecipeGen regenerateDraft(Long userId, Long genId, AiRecipeDtos.CurrentRecipeDTO currentRecipe, String suggestion) {
        if (!rateLimiter.tryAcquire(userId, Math.max(1, perMinuteLimit))) {
            throw new BizException(ResultCode.RATE_LIMITED);
        }
        ensureNoSensitive(suggestion);

        AiRecipeGen original = aiRecipeGenRepository.findByIdAndUserId(genId, userId)
                .orElseThrow(() -> new BizException(ResultCode.AUTH_FORBIDDEN));

        if (suggestion == null || suggestion.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "suggestion 不能为空");
        }
        if (currentRecipe == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "currentRecipe 不能为空");
        }

        String baseDraft = toCurrentRecipeJson(currentRecipe);
        if (baseDraft == null || baseDraft.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "currentRecipe 不能为空");
        }

        int nextVersion = (original.getVersion() == null ? 1 : original.getVersion() + 1);
        AiRecipeGen gen = new AiRecipeGen();
        gen.setUserId(userId);
        gen.setModel(original.getModel() == null || original.getModel().isBlank() ? defaultModel : original.getModel());
        gen.setStatus(0);
        gen.setErrorMessage(null);
        gen.setVersion(nextVersion);
        gen.setSuggestion(suggestion);
        gen.setRequestJson(buildRequestJson(Map.of(
                "baseGenId", String.valueOf(genId),
                "version", String.valueOf(nextVersion),
                "currentRecipe", baseDraft,
                "suggestion", suggestion
        )));
        String prompt = buildRegeneratePrompt(baseDraft, suggestion);
        gen.setPrompt(prompt);
        gen = aiRecipeGenRepository.save(gen);

        try {
            String draftJson = deepSeekClient.generateRecipeDraftJson(gen.getModel(), prompt);
            validateDraftJson(draftJson);
            String finalDraftJson = draftJson;
            if (aiImageEnabled) {
                try {
                    String coverUrl = aiImageService.generateCover(userId, draftJson, null, null, null, null).coverUrl();
                    if (coverUrl != null && !coverUrl.isBlank()) {
                        finalDraftJson = injectCoverUrl(draftJson, coverUrl);
                    }
                } catch (BizException e) {
                    if (!aiImageFailSoft) {
                        throw e;
                    }
                } catch (Exception e) {
                    if (!aiImageFailSoft) {
                        throw new BizException(ResultCode.SERVER_ERROR, "封面图生成失败");
                    }
                }
            }
            gen.setDraftJson(finalDraftJson);
            gen.setStatus(1);
            gen.setErrorMessage(null);
            AiRecipeGen saved = aiRecipeGenRepository.save(gen);
            return saved;
        } catch (BizException e) {
            gen.setStatus(2);
            gen.setErrorMessage(truncate(e.getMessage(), 500));
            aiRecipeGenRepository.save(gen);
            throw e;
        } catch (Exception e) {
            gen.setStatus(2);
            gen.setErrorMessage(truncate("再生成失败", 500));
            aiRecipeGenRepository.save(gen);
            throw new BizException(ResultCode.SERVER_ERROR, "再生成失败");
        }
    }

    @Override
    @Transactional
    public AiRecipeGen submitGenerateAsync(Long userId, String ingredients, String preferences, String method, String constraints, Integer servings) {
        ensureNoSensitive(preferences);
        ensureNoSensitive(constraints);

        String rateKey = GEN_RATE_KEY_PREFIX + userId;
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(rateKey, "1", GEN_RATE_TTL);
        if (acquired == null || !acquired) {
            throw new BizException(ResultCode.RATE_LIMITED, "操作太频繁，请稍后");
        }

        int safeServings = (servings == null ? 1 : servings);
        String requestJson = buildGenerateRequestJson(
                ingredients,
                Optional.ofNullable(preferences).orElse(""),
                Optional.ofNullable(method).orElse(""),
                Optional.ofNullable(constraints).orElse(""),
                safeServings
        );
        String prompt = buildGeneratePrompt(ingredients, preferences, method, constraints, safeServings);

        String md5 = md5Hex(requestJson);
        String cacheKey = GEN_CACHE_KEY_PREFIX + md5;
        String cachedDraftJson = stringRedisTemplate.opsForValue().get(cacheKey);
        if (cachedDraftJson != null && !cachedDraftJson.isBlank()) {
            String finalDraftJson = cachedDraftJson;
            if (aiImageEnabled) {
                String existingCoverUrl = extractString(cachedDraftJson, COVER_URL_PATTERN)
                        .map(this::unescapeJsonString)
                        .orElse("");
                if (existingCoverUrl == null || existingCoverUrl.isBlank()) {
                    try {
                        String coverUrl = aiImageService.generateCover(userId, cachedDraftJson, null, null, null, null).coverUrl();
                        if (coverUrl != null && !coverUrl.isBlank()) {
                            finalDraftJson = injectCoverUrl(cachedDraftJson, coverUrl);
                            stringRedisTemplate.opsForValue().set(cacheKey, finalDraftJson, GEN_CACHE_TTL);
                        }
                    } catch (BizException e) {
                        if (!aiImageFailSoft) {
                            throw e;
                        }
                    } catch (Exception e) {
                        if (!aiImageFailSoft) {
                            throw new BizException(ResultCode.SERVER_ERROR, "封面图生成失败");
                        }
                    }
                }
            }
            AiRecipeGen cached = new AiRecipeGen();
            cached.setUserId(userId);
            cached.setModel("deepseek-v4-pro");
            cached.setRequestJson(requestJson);
            cached.setPrompt(prompt);
            cached.setDraftJson(finalDraftJson);
            cached.setStatus(1);
            cached.setErrorMessage(null);
            cached.setVersion(1);
            return aiRecipeGenRepository.save(cached);
        }

        AiRecipeGen gen = new AiRecipeGen();
        gen.setUserId(userId);
        gen.setModel("deepseek-v4-pro");
        gen.setRequestJson(requestJson);
        gen.setPrompt(prompt);
        gen.setStatus(0);
        gen.setErrorMessage(null);
        gen.setVersion(1);
        gen = aiRecipeGenRepository.save(gen);

        stringRedisTemplate.opsForList().rightPush(GEN_QUEUE_KEY, String.valueOf(gen.getId()));
        return gen;
    }

    @Override
    public AiRecipeGenStatus getGenStatus(Long userId, Long genId) {
        AiRecipeGen gen = aiRecipeGenRepository.findByIdAndUserId(genId, userId)
                .orElseThrow(() -> new BizException(ResultCode.AUTH_FORBIDDEN));

        Integer status = gen.getStatus();
        String draftJson = (status != null && status == 1) ? gen.getDraftJson() : null;
        String errorMessage = (status != null && status == 2) ? gen.getErrorMessage() : null;
        return new AiRecipeGenStatus(status, draftJson, errorMessage);
    }

    @Override
    @Transactional
    public AiRecipeGen submitRegenerateAsync(Long userId, Long genId, AiRecipeDtos.CurrentRecipeDTO currentRecipe, String suggestion) {
        ensureNoSensitive(suggestion);

        AiRecipeGen original = aiRecipeGenRepository.findByIdAndUserId(genId, userId)
                .orElseThrow(() -> new BizException(ResultCode.AUTH_FORBIDDEN));

        if (suggestion == null || suggestion.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "suggestion 不能为空");
        }
        if (currentRecipe == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "currentRecipe 不能为空");
        }

        String baseDraft = toCurrentRecipeJson(currentRecipe);
        if (baseDraft == null || baseDraft.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "currentRecipe 不能为空");
        }

        int nextVersion = (original.getVersion() == null ? 1 : original.getVersion() + 1);
        AiRecipeGen gen = new AiRecipeGen();
        gen.setUserId(userId);
        gen.setModel(original.getModel() == null || original.getModel().isBlank() ? "deepseek-v4-pro" : original.getModel());
        gen.setStatus(0);
        gen.setErrorMessage(null);
        gen.setVersion(nextVersion);
        gen.setSuggestion(suggestion);
        String requestJson = buildRegenerateRequestJson(genId, nextVersion, baseDraft, suggestion);
        gen.setRequestJson(requestJson);
        gen.setPrompt(buildRegeneratePrompt(baseDraft, suggestion));
        gen = aiRecipeGenRepository.save(gen);

        stringRedisTemplate.opsForList().rightPush(GEN_QUEUE_KEY, String.valueOf(gen.getId()));
        return gen;
    }

    public boolean tryLockGen(Long genId) {
        String lockKey = GEN_LOCK_KEY_PREFIX + genId;
        Boolean ok = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", GEN_LOCK_TTL);
        return ok != null && ok;
    }

    public void unlockGen(Long genId) {
        stringRedisTemplate.delete(GEN_LOCK_KEY_PREFIX + genId);
    }

    public void writeGenCache(String requestJson, String draftJson) {
        String md5 = md5Hex(requestJson);
        stringRedisTemplate.opsForValue().set(GEN_CACHE_KEY_PREFIX + md5, draftJson, GEN_CACHE_TTL);
    }

    public String buildGeneratePromptForAsync(String ingredients, String preferences, String method, String constraints, int servings) {
        return buildGeneratePrompt(ingredients, preferences, method, constraints, servings);
    }

    public String buildRegeneratePromptForAsync(String currentRecipe, String suggestion) {
        return buildRegeneratePrompt(currentRecipe, suggestion);
    }

    public void validateDraftJsonForAsync(String draftJson) {
        validateDraftJson(draftJson);
    }

    public String injectCoverUrlForAsync(String draftJson, String coverUrl) {
        return injectCoverUrl(draftJson, coverUrl);
    }

    public String unescapeJsonStringForAsync(String s) {
        return unescapeJsonString(s);
    }

    private String toCurrentRecipeJson(AiRecipeDtos.CurrentRecipeDTO dto) {
        if (dto == null) {
            return "";
        }
        String nutritionJson = dto.getNutritionJson();
        if ((nutritionJson == null || nutritionJson.isBlank()) && dto.getNutrition() != null) {
            nutritionJson = toNutritionJson(dto.getNutrition());
        }
        String ingredientsJson = dto.getIngredientsJson();
        if ((ingredientsJson == null || ingredientsJson.isBlank()) && dto.getIngredients() != null) {
            ingredientsJson = toIngredientsJson(dto.getIngredients());
        }
        String stepsJson = dto.getStepsJson();
        if ((stepsJson == null || stepsJson.isBlank()) && dto.getSteps() != null) {
            stepsJson = toStepsJson(dto.getSteps());
        }
        String tagsJson = dto.getTagsJson();
        if ((tagsJson == null || tagsJson.isBlank()) && dto.getTags() != null) {
            tagsJson = toTagsJson(dto.getTags());
        }
        StringBuilder sb = new StringBuilder(512);
        sb.append("{");
        boolean first = true;
        first = appendJsonField(sb, "name", dto.getName(), first);
        first = appendJsonField(sb, "summary", dto.getSummary(), first);
        first = appendJsonField(sb, "coverUrl", dto.getCoverUrl(), first);
        first = appendJsonField(sb, "cookTime", dto.getCookTime(), first);
        first = appendJsonField(sb, "categoryId", dto.getCategoryId(), first);
        first = appendJsonField(sb, "calories", dto.getCalories(), first);
        first = appendJsonField(sb, "nutritionJson", nutritionJson, first);
        first = appendJsonField(sb, "ingredientsJson", ingredientsJson, first);
        first = appendJsonField(sb, "stepsJson", stepsJson, first);
        first = appendJsonField(sb, "tagsJson", tagsJson, first);
        if (dto.getNutrition() != null) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("\"nutrition\":").append(toNutritionJson(dto.getNutrition()));
        }
        if (dto.getIngredients() != null) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("\"ingredients\":").append(toIngredientsJson(dto.getIngredients()));
        }
        if (dto.getSteps() != null) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("\"steps\":").append(toStepsJson(dto.getSteps()));
        }
        if (dto.getTags() != null) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("\"tags\":").append(toTagsJson(dto.getTags()));
        }
        sb.append("}");
        return sb.toString();
    }

    private String injectCoverUrl(String draftJson, String coverUrl) {
        if (draftJson == null) {
            return null;
        }
        String safeUrl = coverUrl == null ? "" : coverUrl.trim();
        String escaped = escapeJson(safeUrl);
        Matcher m = COVER_URL_REPLACE_PATTERN.matcher(draftJson);
        if (m.find()) {
            StringBuilder sb = new StringBuilder(draftJson.length() + 32);
            sb.append(draftJson, 0, m.start(2));
            sb.append(escaped);
            sb.append(draftJson, m.end(2), draftJson.length());
            return sb.toString();
        }
        int idx = draftJson.lastIndexOf('}');
        if (idx < 0) {
            return draftJson;
        }
        String insert = ",\"coverUrl\":\"" + escaped + "\"";
        return draftJson.substring(0, idx) + insert + draftJson.substring(idx);
    }

    private boolean appendJsonField(StringBuilder sb, String key, String value, boolean first) {
        if (value == null) {
            return first;
        }
        if (!first) {
            sb.append(",");
        }
        sb.append("\"").append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append("\"");
        return false;
    }

    private boolean appendJsonField(StringBuilder sb, String key, Integer value, boolean first) {
        if (value == null) {
            return first;
        }
        if (!first) {
            sb.append(",");
        }
        sb.append("\"").append(escapeJson(key)).append("\":").append(value);
        return false;
    }

    private String toNutritionJson(AiRecipeDtos.NutritionDTO nutrition) {
        StringBuilder sb = new StringBuilder(128);
        sb.append("{");
        boolean first = true;
        first = appendJsonField(sb, "calories", nutrition.getCalories(), first);
        first = appendJsonField(sb, "protein", nutrition.getProtein(), first);
        first = appendJsonField(sb, "fat", nutrition.getFat(), first);
        first = appendJsonField(sb, "carbs", nutrition.getCarbs(), first);
        first = appendJsonField(sb, "fiber", nutrition.getFiber(), first);
        first = appendJsonField(sb, "sodium", nutrition.getSodium(), first);
        sb.append("}");
        return sb.toString();
    }

    private String toIngredientsJson(List<AiRecipeDtos.IngredientDTO> list) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("[");
        for (int i = 0; i < list.size(); i++) {
            AiRecipeDtos.IngredientDTO it = list.get(i);
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{");
            sb.append("\"name\":\"").append(escapeJson(it == null ? "" : it.getName())).append("\",");
            sb.append("\"amount\":\"").append(escapeJson(it == null ? "" : it.getAmount())).append("\"");
            sb.append("}");
        }
        sb.append("]");
        return sb.toString();
    }

    private String toStepsJson(List<AiRecipeDtos.StepDTO> list) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("[");
        for (int i = 0; i < list.size(); i++) {
            AiRecipeDtos.StepDTO it = list.get(i);
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{");
            sb.append("\"stepNo\":").append(it == null || it.getStepNo() == null ? 0 : it.getStepNo()).append(",");
            String image = (it == null || it.getImage() == null) ? "" : it.getImage();
            sb.append("\"image\":\"").append(escapeJson(image)).append("\",");
            sb.append("\"text\":\"").append(escapeJson(it == null ? "" : it.getText())).append("\"");
            sb.append("}");
        }
        sb.append("]");
        return sb.toString();
    }

    private String toTagsJson(List<String> list) {
        StringBuilder sb = new StringBuilder(128);
        sb.append("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("\"").append(escapeJson(list.get(i))).append("\"");
        }
        sb.append("]");
        return sb.toString();
    }

    @Override
    @Transactional
    public Recipe saveGenerated(Long userId, Long genId, String name, String summary, String coverUrl, Integer cookTime, Integer categoryId, Integer calories,
                                String nutritionJson, String ingredientsJson, String stepsJson, String tagsJson) {
        AiRecipeGen gen = aiRecipeGenRepository.findByIdAndUserId(genId, userId)
                .orElseThrow(() -> new BizException(ResultCode.AUTH_FORBIDDEN));
        if (gen.getStatus() == null || gen.getStatus() != 1) {
            throw new BizException(ResultCode.PARAM_ERROR, "生成记录状态不可保存");
        }
        if (gen.getDraftJson() == null || gen.getDraftJson().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "生成结果为空");
        }
        ValidatedDraft draft = validateDraftJson(gen.getDraftJson());

        String finalName = pickNonBlank(name, draft.name());
        String finalSummary = pickNonBlank(summary, draft.summary());
        String finalCoverUrl = pickNonBlank(coverUrl, draft.coverUrl());
        Integer finalCookTime = (cookTime != null ? cookTime : draft.cookTime());
        Integer finalCategoryId = resolveCategoryId(categoryId != null ? categoryId : draft.categoryId());
        Integer finalCalories = (calories != null ? calories : draft.calories());
        String finalNutritionJson = pickNonBlank(nutritionJson, draft.nutritionJson());
        String finalIngredientsJson = pickNonBlank(ingredientsJson, draft.ingredientsJson());
        String finalStepsJson = pickNonBlank(stepsJson, draft.stepsJson());
        String finalTagsJson = pickNonBlank(tagsJson, draft.tagsJson());

        validateIngredientsJson(finalIngredientsJson);
        validateStepsJsonStrict(finalStepsJson);

        Recipe recipe = new Recipe();
        recipe.setAuthorId(userId);
        recipe.setName(finalName);
        recipe.setSummary(finalSummary);
        recipe.setCoverUrl(finalCoverUrl);
        recipe.setCookTime(finalCookTime);
        recipe.setCategoryId(finalCategoryId);
        recipe.setCalories(finalCalories);
        recipe.setNutritionJson(finalNutritionJson);
        recipe.setIngredientsJson(finalIngredientsJson);
        recipe.setStepsJson(finalStepsJson);
        recipe.setTagsJson(finalTagsJson);
        recipe.setStatus(0);
        Recipe saved = recipeRepository.save(recipe);
        ingredientHitService.batchIncrementFromJson(finalIngredientsJson);
        return saved;
    }

    private void ensureNoSensitive(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        List<String> words = parseSensitiveWords();
        if (words.isEmpty()) {
            return;
        }
        for (String w : words) {
            if (!w.isBlank() && text.contains(w)) {
                throw new BizException(ResultCode.PARAM_ERROR, "输入包含敏感词");
            }
        }
    }

    private List<String> parseSensitiveWords() {
        if (sensitiveWords == null || sensitiveWords.isBlank()) {
            return List.of();
        }
        return List.of(sensitiveWords.split(","));
    }

    private String buildGeneratePrompt(String ingredients, String preferences, String method, String constraints, int servings) {
        return """
                目标：生成一个可直接落库并供前端二次 JSON.parse 的食谱草稿。
                约束：
                1) 输出必须为单个 JSON object，不允许 markdown，不允许解释性文字。
                2) 必填字段：name, ingredientsJson, stepsJson, cookTime；建议包含 summary, coverUrl, categoryId, calories, nutritionJson, tagsJson。
                3) ingredientsJson/stepsJson/tagsJson 必须是 JSON 字符串（stringify 后的字符串），不是数组/对象本身。
                4) stepsJson 中每个元素必须包含 stepNo(从1递增连续)/image(允许空字符串但禁止 null)/text(非空)。
                5) name 不超过20字，summary 不超过60字。
                6) cookTime 为整数分钟（JSON number），范围 1-240，禁止输出 0，禁止输出字符串（如 "30分钟"）。
                7) ingredientsJson 中每个元素必须包含 name(非空) 和 amount(非空，如'2个'、'100g'、'适量')，严禁缺少 amount 或 amount 为空字符串。
                8) nutritionJson 必须使用以下固定键名（英文缩写）：protein, carbs, fat。值为纯数字字符串（不含单位），如：{"protein":"25","carbs":"50","fat":"15"}。严禁使用中文键名或英文全拼 carbohydrates。
                输入：
                食材：%s
                口味偏好：%s
                烹饪方式：%s
                忌口/约束：%s
                份数：%d
                """.formatted(
                Optional.ofNullable(ingredients).orElse(""),
                Optional.ofNullable(preferences).orElse(""),
                Optional.ofNullable(method).orElse(""),
                Optional.ofNullable(constraints).orElse(""),
                servings
        );
    }

    private String buildRegeneratePrompt(String currentRecipe, String suggestion) {
        return """
                你需要基于“当前食谱草稿”和“用户修改建议”生成新的食谱草稿。
                约束保持一致：
                1) 输出必须为单个 JSON object，不允许 markdown，不允许解释性文字。
                2) ingredientsJson/stepsJson/tagsJson 必须是 JSON 字符串（stringify 后的字符串）。
                3) stepsJson 中 stepNo 从1递增连续，image 允许空字符串但禁止 null，text 非空。
                4) name 不超过20字，summary 不超过60字。
                5) cookTime 为整数分钟（JSON number），范围 1-240，禁止输出 0，禁止输出字符串（如 "30分钟"）。
                6) 必须落实用户修改建议，并在 ingredientsJson 和/或 stepsJson 中体现差异；禁止原样输出当前食谱。
                7) 如果建议与当前食谱冲突或不可执行，仍需给出最合理的替代调整方案，不能忽略建议。
                当前食谱：%s
                用户修改建议：%s
                """.formatted(currentRecipe, suggestion);
    }

    private ValidatedDraft validateDraftJson(String draftJson) {
        if (draftJson == null || draftJson.isBlank()) {
            throw new BizException(ResultCode.SERVER_ERROR, "模型返回空 JSON");
        }
        System.out.println(draftJson);
        if (!draftJson.trim().startsWith("{") || !draftJson.trim().endsWith("}")) {
            throw new BizException(ResultCode.SERVER_ERROR, "模型返回非 JSON object");
        }
        String name = extractString(draftJson, NAME_PATTERN).orElseThrow(() -> new BizException(ResultCode.SERVER_ERROR, "缺少 name"));
        String ingredientsJsonEscaped = extractString(draftJson, INGREDIENTS_JSON_PATTERN).orElseThrow(() -> new BizException(ResultCode.SERVER_ERROR, "缺少 ingredientsJson"));
        String stepsJsonEscaped = extractString(draftJson, STEPS_JSON_PATTERN).orElseThrow(() -> new BizException(ResultCode.SERVER_ERROR, "缺少 stepsJson"));

        String summary = extractString(draftJson, SUMMARY_PATTERN).orElse(null);
        String coverUrl = extractString(draftJson, COVER_URL_PATTERN).orElse(null);
        Integer cookTime = extractInt(draftJson, COOK_TIME_PATTERN).orElseThrow(() -> new BizException(ResultCode.SERVER_ERROR, "缺少 cookTime"));
        if (cookTime <= 0 || cookTime > 240) {
            throw new BizException(ResultCode.SERVER_ERROR, "cookTime 范围 1-240");
        }
        Integer categoryId = extractInt(draftJson, CATEGORY_ID_PATTERN).orElse(null);
        Integer calories = extractInt(draftJson, CALORIES_PATTERN).orElse(null);
        String nutritionJson = extractString(draftJson, NUTRITION_JSON_PATTERN).map(this::unescapeJsonString).orElse(null);
        String tagsJson = extractString(draftJson, TAGS_JSON_PATTERN).map(this::unescapeJsonString).orElse(null);

        String ingredientsJson = unescapeJsonString(ingredientsJsonEscaped);
        String stepsJson = unescapeJsonString(stepsJsonEscaped);

        validateIngredientsJson(ingredientsJson);
        validateStepsJsonStrict(stepsJson);

        return new ValidatedDraft(
                unescapeJsonString(name),
                summary == null ? null : unescapeJsonString(summary),
                coverUrl == null ? null : unescapeJsonString(coverUrl),
                cookTime,
                categoryId,
                calories,
                nutritionJson,
                ingredientsJson,
                stepsJson,
                tagsJson
        );
    }

    private void validateIngredientsJson(String ingredientsJson) {
        if (ingredientsJson == null || ingredientsJson.trim().isEmpty()) {
            throw new BizException(ResultCode.SERVER_ERROR, "ingredientsJson 为空");
        }
        String normalized = ingredientsJson.trim();
        if (!normalized.startsWith("[") || !normalized.endsWith("]")) {
            throw new BizException(ResultCode.SERVER_ERROR, "ingredientsJson 必须是数组");
        }
        if (NULL_VALUE_PATTERN.matcher(normalized).find()) {
            throw new BizException(ResultCode.SERVER_ERROR, "ingredientsJson 禁止包含 null");
        }
        int objectCount = 0;
        Matcher objectMatcher = JSON_OBJECT_PATTERN.matcher(normalized);
        while (objectMatcher.find()) {
            objectCount++;
            String ingredientObj = objectMatcher.group();
            Matcher nameMatcher = INGREDIENT_NAME_PATTERN.matcher(ingredientObj);
            if (!nameMatcher.find() || nameMatcher.group(1) == null || nameMatcher.group(1).trim().isEmpty()) {
                throw new BizException(ResultCode.SERVER_ERROR, "ingredientsJson.name 不能为空");
            }
            Matcher amountMatcher = INGREDIENT_AMOUNT_PATTERN.matcher(ingredientObj);
            if (!amountMatcher.find() || amountMatcher.group(1) == null || amountMatcher.group(1).trim().isEmpty()) {
                throw new BizException(ResultCode.SERVER_ERROR, "ingredientsJson.amount 不能为空");
            }
        }
        if (objectCount == 0) {
            throw new BizException(ResultCode.SERVER_ERROR, "ingredientsJson 不能为空数组");
        }
    }

    private void validateStepsJsonStrict(String stepsJson) {
        if (stepsJson == null || stepsJson.trim().isEmpty()) {
            throw new BizException(ResultCode.SERVER_ERROR, "stepsJson 为空");
        }
        String normalized = stepsJson.trim();
        if (!normalized.startsWith("[") || !normalized.endsWith("]")) {
            throw new BizException(ResultCode.SERVER_ERROR, "stepsJson 必须是数组");
        }
        if (NULL_VALUE_PATTERN.matcher(normalized).find()) {
            throw new BizException(ResultCode.SERVER_ERROR, "stepsJson 禁止包含 null");
        }
        int objectCount = 0;
        int expectedStepNo = 1;
        Matcher objectMatcher = JSON_OBJECT_PATTERN.matcher(normalized);
        while (objectMatcher.find()) {
            objectCount++;
            String stepObj = objectMatcher.group();
            Matcher stepNoMatcher = STEP_NO_PATTERN.matcher(stepObj);
            if (!stepNoMatcher.find()) {
                throw new BizException(ResultCode.SERVER_ERROR, "stepsJson.stepNo 缺失");
            }
            int stepNo = Integer.parseInt(stepNoMatcher.group(1));
            if (stepNo != expectedStepNo) {
                throw new BizException(ResultCode.SERVER_ERROR, "stepsJson.stepNo 必须从 1 开始且连续递增");
            }
            expectedStepNo++;
            Matcher textMatcher = STEP_TEXT_PATTERN.matcher(stepObj);
            if (!textMatcher.find() || textMatcher.group(1) == null || textMatcher.group(1).trim().isEmpty()) {
                throw new BizException(ResultCode.SERVER_ERROR, "stepsJson.text 不能为空");
            }
            if (STEP_IMAGE_NULL_PATTERN.matcher(stepObj).find()) {
                throw new BizException(ResultCode.SERVER_ERROR, "stepsJson.image 禁止为 null");
            }
            Matcher imageStringMatcher = STEP_IMAGE_STRING_PATTERN.matcher(stepObj);
            if (!imageStringMatcher.find()) {
                throw new BizException(ResultCode.SERVER_ERROR, "stepsJson.image 缺失");
            }
        }
        if (objectCount == 0) {
            throw new BizException(ResultCode.SERVER_ERROR, "stepsJson 不能为空数组");
        }
    }

    private Optional<String> extractString(String json, Pattern pattern) {
        Matcher m = pattern.matcher(json);
        if (!m.find()) {
            return Optional.empty();
        }
        return Optional.ofNullable(m.group(1));
    }

    private Optional<Integer> extractInt(String json, Pattern pattern) {
        Matcher m = pattern.matcher(json);
        if (!m.find()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Integer.parseInt(m.group(1)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private String pickNonBlank(String prefer, String fallback) {
        if (prefer != null && !prefer.isBlank()) {
            return prefer;
        }
        return fallback;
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

    private String buildRequestJson(Map<String, String> fields) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> e : fields.entrySet()) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("\"").append(escapeJson(e.getKey())).append("\":");
            String v = e.getValue();
            if (v != null && v.matches("\\d+")) {
                sb.append(v);
            } else {
                sb.append("\"").append(escapeJson(v)).append("\"");
            }
        }
        sb.append("}");
        return sb.toString();
    }

    private String buildGenerateRequestJson(String ingredients, String preferences, String method, String constraints, int servings) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("{");
        sb.append("\"ingredients\":\"").append(escapeJson(ingredients)).append("\",");
        sb.append("\"preferences\":\"").append(escapeJson(preferences)).append("\",");
        sb.append("\"method\":\"").append(escapeJson(method)).append("\",");
        sb.append("\"constraints\":\"").append(escapeJson(constraints)).append("\",");
        sb.append("\"servings\":").append(servings);
        sb.append("}");
        return sb.toString();
    }

    private String buildRegenerateRequestJson(Long baseGenId, int version, String currentRecipe, String suggestion) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("{");
        sb.append("\"baseGenId\":").append(baseGenId).append(",");
        sb.append("\"version\":").append(version).append(",");
        sb.append("\"currentRecipe\":\"").append(escapeJson(currentRecipe)).append("\",");
        sb.append("\"suggestion\":\"").append(escapeJson(suggestion)).append("\"");
        sb.append("}");
        return sb.toString();
    }

    private String md5Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new BizException(ResultCode.SERVER_ERROR, "md5 计算失败");
        }
    }

    private String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private String unescapeJsonString(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (i + 1 >= s.length()) {
                sb.append('\\');
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case '\\' -> sb.append('\\');
                case '"' -> sb.append('"');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (i + 4 < s.length()) {
                        String hex = s.substring(i + 1, i + 5);
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        } catch (NumberFormatException ex) {
                            sb.append("\\u").append(hex);
                            i += 4;
                        }
                    } else {
                        sb.append("\\u");
                    }
                }
                default -> sb.append(n);
            }
        }
        return sb.toString();
    }

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    private record ValidatedDraft(
            String name,
            String summary,
            String coverUrl,
            Integer cookTime,
            Integer categoryId,
            Integer calories,
            String nutritionJson,
            String ingredientsJson,
            String stepsJson,
            String tagsJson
    ) {
    }

    private static class SlidingWindowRateLimiter {

        private final ConcurrentHashMap<Long, Deque<Long>> userToTimestamps = new ConcurrentHashMap<>();

        boolean tryAcquire(Long userId, int limitPerMinute) {
            if (userId == null) {
                return true;
            }
            long now = System.currentTimeMillis();
            long windowStart = now - 60_000L;
            Deque<Long> deque = userToTimestamps.computeIfAbsent(userId, k -> new ArrayDeque<>());
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst() < windowStart) {
                    deque.pollFirst();
                }
                if (deque.size() >= limitPerMinute) {
                    return false;
                }
                deque.addLast(now);
                return true;
            }
        }
    }
}
