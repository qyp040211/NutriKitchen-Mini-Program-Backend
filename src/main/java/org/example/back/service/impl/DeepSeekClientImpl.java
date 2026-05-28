package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.service.DeepSeekClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class DeepSeekClientImpl implements DeepSeekClient {

    private static final Pattern CONTENT_PATTERN = Pattern.compile("\"content\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);

    @Value("${deepseek.chat-completions-url:https://api.deepseek.com/v1/chat/completions}")
    private String chatCompletionsUrl;

    @Value("${deepseek.api-key:}")
    private String apiKey;

    @Value("${deepseek.timeout-seconds:30}")
    private int timeoutSeconds;

    @Value("${deepseek.max-retries:0}")
    private int maxRetries;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public String generateRecipeDraftJson(String model, String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek API Key 未配置");
        }
        String requestBody = buildRequestBody(model, prompt);
        int attempts = Math.max(0, maxRetries) + 1;
        for (int i = 1; i <= attempts; i++) {
            try {
                String raw = doPost(requestBody);
                String content = extractFirstContent(raw);
                return sanitizeToSingleJsonObject(content);
            } catch (BizException e) {
                if (i >= attempts) {
                    throw e;
                }
            } catch (Exception e) {
                if (i >= attempts) {
                    throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek 调用失败");
                }
            }
        }
        throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek 调用失败");
    }

    private String doPost(String requestBody) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(chatCompletionsUrl))
            .timeout(Duration.ofSeconds(timeoutSeconds))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Authorization", "Bearer " + apiKey)
            .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
            .build();
        HttpResponse<String> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() / 100 != 2) {
            String body = resp.body();
            String detail = (body == null ? "" : body.trim());
            if (detail.length() > 800) {
                detail = detail.substring(0, 800);
            }
            throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek HTTP " + resp.statusCode() + ": " + detail);
        }
        if (resp.body() == null || resp.body().isBlank()) {
            throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek 返回空响应");
        }
        return resp.body();
    }

    private String buildRequestBody(String model, String prompt) {
        String safeModel = model == null || model.isBlank() ? "deepseek-chat" : model.trim();
        String system = """
                你是一个严谨的后端 JSON 生成器。
                输出必须为单个 JSON object，不允许 markdown 代码块，不允许多余文字。
                ingredientsJson/stepsJson/tagsJson 必须是 JSON 字符串（stringify 后的字符串）。
                stepsJson 数组元素必须包含 stepNo(从1开始)/image(可为空字符串)/text。
                name 不超过20字，summary 不超过60字。
                """;
        return "{"
                + "\"model\":\"" + escapeJson(safeModel) + "\","
                + "\"messages\":["
                + "{\"role\":\"system\",\"content\":\"" + escapeJson(system) + "\"},"
                + "{\"role\":\"user\",\"content\":\"" + escapeJson(prompt) + "\"}"
                + "],"
                + "\"stream\":false,"
                + "\"temperature\":0.2"
                + "}";
    }

    private String extractFirstContent(String rawResponse) {
        Matcher m = CONTENT_PATTERN.matcher(rawResponse);
        if (!m.find()) {
            throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek 响应解析失败");
        }
        return unescapeJsonString(m.group(1));
    }

    private String sanitizeToSingleJsonObject(String content) {
        if (content == null) {
            throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek 返回内容为空");
        }
        String s = content.trim();
        int firstBrace = s.indexOf('{');
        int lastBrace = s.lastIndexOf('}');
        if (firstBrace < 0 || lastBrace < 0 || lastBrace <= firstBrace) {
            throw new BizException(ResultCode.SERVER_ERROR, "DeepSeek 返回非 JSON object");
        }
        return s.substring(firstBrace, lastBrace + 1).trim();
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
}
