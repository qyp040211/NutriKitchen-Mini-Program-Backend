package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.AiRecipeGen;
import org.example.back.repository.AiRecipeGenRepository;
import org.example.back.service.AiImageService;
import org.example.back.service.DeepSeekClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiRecipeAsyncWorker {

    private static final String GEN_QUEUE_KEY = "gen:queue";

    private static final Pattern INGREDIENTS_PATTERN = Pattern.compile("\"ingredients\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern PREFERENCES_PATTERN = Pattern.compile("\"preferences\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern METHOD_PATTERN = Pattern.compile("\"method\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern CONSTRAINTS_PATTERN = Pattern.compile("\"constraints\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern SERVINGS_PATTERN = Pattern.compile("\"servings\"\\s*:\\s*(\\d+)");

    private static final Pattern CURRENT_RECIPE_PATTERN = Pattern.compile("\"currentRecipe\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern SUGGESTION_PATTERN = Pattern.compile("\"suggestion\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);

    private final StringRedisTemplate stringRedisTemplate;
    private final AiRecipeGenRepository aiRecipeGenRepository;
    private final DeepSeekClient deepSeekClient;
    private final AiImageService aiImageService;
    private final AiRecipeServiceImpl aiRecipeService;

    @Value("${app.ai.image.enabled:false}")
    private boolean aiImageEnabled;

    @Value("${app.ai.image.fail-soft:true}")
    private boolean aiImageFailSoft;

    private ExecutorService executor;

    @PostConstruct
    public void start() {
        executor = Executors.newFixedThreadPool(3);
        for (int i = 0; i < 3; i++) {
            executor.submit(this::runLoop);
        }
    }

    @PreDestroy
    public void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void runLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                String genIdStr = stringRedisTemplate.opsForList().leftPop(GEN_QUEUE_KEY);
                if (genIdStr == null || genIdStr.isBlank()) {
                    Thread.sleep(1000);
                    continue;
                }
                Long genId;
                try {
                    genId = Long.parseLong(genIdStr.trim());
                } catch (NumberFormatException e) {
                    continue;
                }

                if (!aiRecipeService.tryLockGen(genId)) {
                    continue;
                }

                try {
                    processOne(genId);
                } finally {
                    aiRecipeService.unlockGen(genId);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("ai gen worker loop error", e);
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void processOne(Long genId) {
        Optional<AiRecipeGen> opt = aiRecipeGenRepository.findById(genId);
        if (opt.isEmpty()) {
            return;
        }
        AiRecipeGen gen = opt.get();
        if (gen.getStatus() == null || gen.getStatus() != 0) {
            return;
        }

        String requestJson = gen.getRequestJson();
        if (requestJson == null || requestJson.isBlank()) {
            return;
        }

        try {
            String prompt = gen.getPrompt();
            if (prompt == null || prompt.isBlank()) {
                prompt = buildPrompt(genId, requestJson);
                gen.setPrompt(prompt);
                aiRecipeGenRepository.save(gen);
            }

            String draftJson = deepSeekClient.generateRecipeDraftJson(gen.getModel(), prompt);
            aiRecipeService.validateDraftJsonForAsync(draftJson);

            String finalDraftJson = draftJson;
            if (aiImageEnabled) {
                try {
                    String coverUrl = aiImageService.generateCover(gen.getUserId(), draftJson, null, null, null, null).coverUrl();
                    if (coverUrl != null && !coverUrl.isBlank()) {
                        finalDraftJson = aiRecipeService.injectCoverUrlForAsync(draftJson, coverUrl);
                    }
                } catch (BizException e) {
                    if (!aiImageFailSoft) {
                        throw e;
                    }
                } catch (Exception e) {
                    if (!aiImageFailSoft) {
                        throw new RuntimeException("封面图生成失败", e);
                    }
                }
            }

            gen.setDraftJson(finalDraftJson);
            gen.setStatus(1);
            gen.setErrorMessage(null);
            aiRecipeGenRepository.save(gen);

            aiRecipeService.writeGenCache(requestJson, finalDraftJson);
        } catch (Exception e) {
            gen.setStatus(2);
            gen.setErrorMessage(truncate(e.getMessage() == null ? "生成失败" : e.getMessage(), 500));
            aiRecipeGenRepository.save(gen);
            log.error("process gen failed: genId={}", genId, e);
        }
    }

    private String buildPrompt(Long genId, String requestJson) {
        Matcher m = CURRENT_RECIPE_PATTERN.matcher(requestJson);
        if (m.find()) {
            String currentRecipe = aiRecipeService.unescapeJsonStringForAsync(m.group(1));
            String suggestion = extractString(requestJson, SUGGESTION_PATTERN).map(aiRecipeService::unescapeJsonStringForAsync).orElse("");
            return aiRecipeService.buildRegeneratePromptForAsync(currentRecipe, suggestion);
        }

        String ingredients = extractString(requestJson, INGREDIENTS_PATTERN).map(aiRecipeService::unescapeJsonStringForAsync).orElse("");
        String preferences = extractString(requestJson, PREFERENCES_PATTERN).map(aiRecipeService::unescapeJsonStringForAsync).orElse("");
        String method = extractString(requestJson, METHOD_PATTERN).map(aiRecipeService::unescapeJsonStringForAsync).orElse("");
        String constraints = extractString(requestJson, CONSTRAINTS_PATTERN).map(aiRecipeService::unescapeJsonStringForAsync).orElse("");
        int servings = extractInt(requestJson, SERVINGS_PATTERN).orElse(1);
        return aiRecipeService.buildGeneratePromptForAsync(ingredients, preferences, method, constraints, servings);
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

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return "";
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }
}
