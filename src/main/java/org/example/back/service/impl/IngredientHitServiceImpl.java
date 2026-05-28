package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.mapper.IngredientMapper;
import org.example.back.mapper.UserIngredientInputMapper;
import org.example.back.service.IngredientHitService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngredientHitServiceImpl implements IngredientHitService {

    private static final Pattern JSON_NAME_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);

    private final IngredientMapper ingredientMapper;
    private final UserIngredientInputMapper userIngredientInputMapper;

    @Override
    @Async
    public void batchIncrement(String ingredientsText) {
        try {
            if (ingredientsText == null || ingredientsText.isBlank()) {
                return;
            }
            String normalized = ingredientsText
                    .replace("，", ",")
                    .replace("、", ",")
                    .replace("；", ",")
                    .replace(";", ",")
                    .replace("\n", ",")
                    .replace("\r", ",")
                    .replace("\t", ",");

            String[] parts = normalized.split(",");
            Map<String, String> unique = new LinkedHashMap<>();
            for (String p : parts) {
                String raw = p == null ? "" : p.trim();
                String normalizedName = cleanName(raw);
                if (normalizedName != null && !normalizedName.isBlank()) {
                    unique.putIfAbsent(normalizedName, raw);
                }
            }
            for (Map.Entry<String, String> e : unique.entrySet()) {
                incrementOrCollect(e.getKey(), e.getValue());
            }
        } catch (Exception e) {
            log.error("ingredient hit failed", e);
        }
    }

    @Override
    @Async
    public void batchIncrementFromJson(String ingredientsJson) {
        try {
            if (ingredientsJson == null || ingredientsJson.isBlank()) {
                return;
            }
            Matcher m = JSON_NAME_PATTERN.matcher(ingredientsJson);
            Map<String, String> unique = new LinkedHashMap<>();
            while (m.find()) {
                String raw = m.group(1);
                String unescaped = unescapeJsonString(raw);
                String rawName = unescaped == null ? "" : unescaped.trim();
                String normalizedName = cleanName(rawName);
                if (normalizedName != null && !normalizedName.isBlank()) {
                    unique.putIfAbsent(normalizedName, rawName);
                }
            }
            for (Map.Entry<String, String> e : unique.entrySet()) {
                incrementOrCollect(e.getKey(), e.getValue());
            }
        } catch (Exception e) {
            log.error("ingredient hit from json failed", e);
        }
    }

    private void incrementOrCollect(String normalizedName, String rawInputText) {
        if (normalizedName == null || normalizedName.isBlank()) {
            return;
        }
        int affected = ingredientMapper.incrementHitCountByName(normalizedName);
        if (affected > 0) {
            return;
        }
        String inputText = rawInputText == null ? normalizedName : rawInputText.trim();
        if (inputText.isBlank()) {
            inputText = normalizedName;
        }
        userIngredientInputMapper.upsertIncrement(inputText, normalizedName);
    }

    private String cleanName(String input) {
        if (input == null) {
            return null;
        }
        String s = input.trim();
        if (s.isBlank()) {
            return null;
        }
        s = s
                .replace("（", "(")
                .replace("）", ")")
                .replace("：", ":");

        int paren = s.indexOf('(');
        if (paren > 0) {
            s = s.substring(0, paren).trim();
        }

        s = s.replaceAll("\\d+.*$", "");
        s = s.replaceAll("[^\\p{IsHan}a-zA-Z]+", "");

        if (s.isBlank() || s.length() > 32) {
            return null;
        }
        return s;
    }

    private String unescapeJsonString(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        return s
                .replace("\\\\", "\\")
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t");
    }
}
