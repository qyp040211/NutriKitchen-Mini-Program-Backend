package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.service.SiliconFlowImageClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class SiliconFlowImageClientImpl implements SiliconFlowImageClient {

    private static final Pattern IMAGE_URL_FIELD_PATTERN = Pattern.compile("\"url\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern IMAGE_STRING_IN_ARRAY_PATTERN = Pattern.compile("\"images\"\\s*:\\s*\\[\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern DATA_URL_STRING_PATTERN = Pattern.compile("\"(data:image/[^\"\\\\]*?base64,[^\"]*)\"", Pattern.DOTALL);

    @Value("${siliconflow.images-generations-url:https://api.siliconflow.cn/v1/images/generations}")
    private String imagesGenerationsUrl;

    @Value("${siliconflow.api-key:}")
    private String apiKey;

    @Value("${siliconflow.model:Kwai-Kolors/Kolors}")
    private String defaultModel;

    @Value("${siliconflow.image-size:1024x1024}")
    private String defaultImageSize;

    @Value("${siliconflow.batch-size:1}")
    private int defaultBatchSize;

    @Value("${siliconflow.guidance-scale:7.5}")
    private double defaultGuidanceScale;

    @Value("${siliconflow.num-inference-steps:20}")
    private int defaultNumInferenceSteps;

    @Value("${siliconflow.timeout-seconds:30}")
    private int timeoutSeconds;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public ImageGenerationResult generate(String prompt,
                                         String negativePrompt,
                                         String imageSize,
                                         Integer batchSize,
                                         Double guidanceScale,
                                         Integer numInferenceSteps,
                                         Long seed) {
        if (!StringUtils.hasText(apiKey)) {
            throw new BizException(ResultCode.SERVER_ERROR, "SiliconFlow API Key 未配置");
        }
        if (!StringUtils.hasText(prompt)) {
            throw new BizException(ResultCode.PARAM_ERROR, "prompt 不能为空");
        }

        String body = buildRequestBody(
                defaultModel,
                prompt,
                Optional.ofNullable(negativePrompt).orElse(""),
                StringUtils.hasText(imageSize) ? imageSize.trim() : defaultImageSize,
                batchSize == null ? defaultBatchSize : batchSize,
                numInferenceSteps == null ? defaultNumInferenceSteps : numInferenceSteps,
                guidanceScale == null ? defaultGuidanceScale : guidanceScale,
                seed
        );

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(imagesGenerationsUrl))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            String traceId = resp.headers().firstValue("x-siliconcloud-trace-id").orElse(null);
            String respBody = resp.body();
            if (resp.statusCode() / 100 != 2) {
                String detail = respBody == null ? "" : respBody.trim();
                if (detail.length() > 800) {
                    detail = detail.substring(0, 800);
                }
                String suffix = traceId == null ? "" : (" traceId=" + traceId);
                throw new BizException(ResultCode.SERVER_ERROR, "SiliconFlow HTTP " + resp.statusCode() + ": " + detail + suffix);
            }
            if (!StringUtils.hasText(respBody)) {
                String suffix = traceId == null ? "" : (" traceId=" + traceId);
                throw new BizException(ResultCode.SERVER_ERROR, "SiliconFlow 返回空响应" + suffix);
            }
            List<String> images = extractImages(respBody);
            String raw = respBody.length() > 2000 ? respBody.substring(0, 2000) : respBody;
            return new ImageGenerationResult(images, traceId, raw);
        } catch (BizException e) {
            throw e;
        } catch (IOException | InterruptedException e) {
            throw new BizException(ResultCode.SERVER_ERROR, "SiliconFlow 调用失败");
        }
    }

    private List<String> extractImages(String json) {
        List<String> images = new ArrayList<>();

        Matcher urlMatcher = IMAGE_URL_FIELD_PATTERN.matcher(json);
        while (urlMatcher.find() && images.size() < 4) {
            String v = unescapeJsonString(urlMatcher.group(1));
            if (StringUtils.hasText(v)) {
                images.add(v.trim());
            }
        }

        if (!images.isEmpty()) {
            return images;
        }

        Matcher imgStrMatcher = IMAGE_STRING_IN_ARRAY_PATTERN.matcher(json);
        while (imgStrMatcher.find() && images.size() < 4) {
            String v = unescapeJsonString(imgStrMatcher.group(1));
            if (StringUtils.hasText(v)) {
                images.add(v.trim());
            }
        }

        if (!images.isEmpty()) {
            return images;
        }

        Matcher dataMatcher = DATA_URL_STRING_PATTERN.matcher(json);
        while (dataMatcher.find() && images.size() < 4) {
            String v = unescapeJsonString(dataMatcher.group(1));
            if (StringUtils.hasText(v)) {
                images.add(v.trim());
            }
        }

        return images;
    }

    private String buildRequestBody(String model,
                                    String prompt,
                                    String negativePrompt,
                                    String imageSize,
                                    int batchSize,
                                    int numInferenceSteps,
                                    double guidanceScale,
                                    Long seed) {
        String safeModel = StringUtils.hasText(model) ? model.trim() : "Kwai-Kolors/Kolors";
        int safeBatch = Math.min(4, Math.max(1, batchSize));
        int safeSteps = Math.min(100, Math.max(1, numInferenceSteps));
        double safeGuidance = Math.min(20.0, Math.max(0.0, guidanceScale));

        StringBuilder sb = new StringBuilder(512);
        sb.append("{");
        sb.append("\"model\":\"").append(escapeJson(safeModel)).append("\",");
        sb.append("\"prompt\":\"").append(escapeJson(prompt)).append("\",");
        sb.append("\"negative_prompt\":\"").append(escapeJson(Optional.ofNullable(negativePrompt).orElse(""))).append("\",");
        sb.append("\"image_size\":\"").append(escapeJson(imageSize)).append("\",");
        sb.append("\"batch_size\":").append(safeBatch).append(",");
        sb.append("\"num_inference_steps\":").append(safeSteps).append(",");
        sb.append("\"guidance_scale\":").append(trimDouble(safeGuidance));
        if (seed != null) {
            long safeSeed = Math.max(0L, Math.min(9_999_999_999L, seed));
            sb.append(",\"seed\":").append(safeSeed);
        }
        sb.append("}");
        return sb.toString();
    }

    private String trimDouble(double v) {
        String s = String.valueOf(v);
        if (s.endsWith(".0")) {
            return s.substring(0, s.length() - 2);
        }
        return s;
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

