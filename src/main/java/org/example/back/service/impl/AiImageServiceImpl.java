package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.service.AiImageService;
import org.example.back.service.FileStorageService;
import org.example.back.service.SiliconFlowImageClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AiImageServiceImpl implements AiImageService {

    private static final Pattern NAME_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern SUMMARY_PATTERN = Pattern.compile("\"summary\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern INGREDIENTS_JSON_PATTERN = Pattern.compile("\"ingredientsJson\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern INGREDIENT_NAME_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]*)\"");

    @Value("${app.ai.image.storage:oss}")
    private String storage;

    @Value("${app.ai.image.rate-limit.per-minute:5}")
    private int perMinuteLimit;

    private final SiliconFlowImageClient siliconFlowImageClient;
    private final FileStorageService fileStorageService;

    private final SlidingWindowRateLimiter rateLimiter = new SlidingWindowRateLimiter();

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public AiImageResult generateCover(Long userId, String recipeDraftJson, Long seed, Double guidanceScale, Integer batchSize, String imageSize) {
        if (!rateLimiter.tryAcquire(userId, Math.max(1, perMinuteLimit))) {
            throw new BizException(ResultCode.RATE_LIMITED);
        }
        if (!StringUtils.hasText(recipeDraftJson)) {
            throw new BizException(ResultCode.PARAM_ERROR, "recipeDraftJson 不能为空");
        }

        DraftInfo info = extractDraftInfo(recipeDraftJson);
        String prompt = buildPrompt(info);
        String negative = "文字，logo，水印，二维码，手，人脸，畸形，低清晰度，模糊，噪点，过曝，血腥，脏乱背景，过多汤汁，塑料感，不自然光泽";

        SiliconFlowImageClient.ImageGenerationResult result = siliconFlowImageClient.generate(
                prompt,
                negative,
                imageSize,
                batchSize,
                guidanceScale,
                null,
                seed
        );
        List<String> images = Optional.ofNullable(result.images()).orElse(List.of());
        if (images.isEmpty() || !StringUtils.hasText(images.getFirst())) {
            throw new BizException(ResultCode.SERVER_ERROR, "图片生成返回为空");
        }

        List<String> batchUrls = new ArrayList<>();
        for (String img : images) {
            if (StringUtils.hasText(img)) {
                batchUrls.add(toCoverUrl(userId, img.trim()));
            }
        }
        if (batchUrls.isEmpty()) {
            throw new BizException(ResultCode.SERVER_ERROR, "图片生成返回为空");
        }
        return new AiImageResult(batchUrls.getFirst(), batchUrls.size() > 1 ? batchUrls : List.of());
    }

    private String toCoverUrl(Long userId, String image) {
        boolean useRemote = StringUtils.hasText(storage) && storage.trim().equalsIgnoreCase("remote");
        if (useRemote && (image.startsWith("http://") || image.startsWith("https://"))) {
            return image;
        }
        ImageBytes imageBytes = toImageBytes(image);
        return fileStorageService.uploadImageBytes(userId, imageBytes.bytes(), imageBytes.contentType(), imageBytes.ext()).url();
    }

    private ImageBytes toImageBytes(String image) {
        if (!StringUtils.hasText(image)) {
            throw new BizException(ResultCode.PARAM_ERROR, "image 不能为空");
        }
        String s = image.trim();
        if (s.startsWith("data:image/")) {
            return decodeDataUrl(s);
        }
        if (s.startsWith("http://") || s.startsWith("https://")) {
            return downloadUrl(s);
        }
        throw new BizException(ResultCode.SERVER_ERROR, "不支持的图片返回格式");
    }

    private ImageBytes decodeDataUrl(String dataUrl) {
        int comma = dataUrl.indexOf(',');
        if (comma <= 0 || comma >= dataUrl.length() - 1) {
            throw new BizException(ResultCode.SERVER_ERROR, "data url 解析失败");
        }
        String meta = dataUrl.substring(5, comma);
        String base64 = dataUrl.substring(comma + 1);
        String contentType = "image/png";
        String lower = meta.toLowerCase();
        int semi = lower.indexOf(';');
        if (semi > 0) {
            contentType = lower.substring(0, semi);
        } else if (lower.contains("/")) {
            contentType = lower;
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new BizException(ResultCode.SERVER_ERROR, "base64 解码失败");
        }
        String ext = contentTypeToExt(contentType);
        return new ImageBytes(bytes, contentType, ext);
    }

    private ImageBytes downloadUrl(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();
            HttpResponse<byte[]> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() / 100 != 2 || resp.body() == null || resp.body().length == 0) {
                throw new BizException(ResultCode.SERVER_ERROR, "下载图片失败");
            }
            String contentType = resp.headers().firstValue("Content-Type").orElse(null);
            if (StringUtils.hasText(contentType)) {
                int idx = contentType.indexOf(';');
                if (idx > 0) {
                    contentType = contentType.substring(0, idx).trim();
                } else {
                    contentType = contentType.trim();
                }
            }
            if (!StringUtils.hasText(contentType) || !contentType.toLowerCase().startsWith("image/")) {
                contentType = detectContentType(resp.body());
            }
            String ext = contentTypeToExt(contentType);
            return new ImageBytes(resp.body(), contentType, ext);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ResultCode.SERVER_ERROR, "下载图片失败");
        }
    }

    private String detectContentType(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return "image/png";
        }
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "image/png";
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if (bytes[0] == 0x52 && bytes[1] == 0x49 && bytes[2] == 0x46 && bytes[3] == 0x46
                && bytes[8] == 0x57 && bytes[9] == 0x45 && bytes[10] == 0x42 && bytes[11] == 0x50) {
            return "image/webp";
        }
        return "image/png";
    }

    private String contentTypeToExt(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return "png";
        }
        String ct = contentType.toLowerCase();
        if (ct.contains("png")) {
            return "png";
        }
        if (ct.contains("jpeg") || ct.contains("jpg")) {
            return "jpg";
        }
        if (ct.contains("webp")) {
            return "webp";
        }
        return "png";
    }

    private DraftInfo extractDraftInfo(String draftJson) {
        String name = extractString(draftJson, NAME_PATTERN).map(this::unescapeJsonString).orElse("");
        String summary = extractString(draftJson, SUMMARY_PATTERN).map(this::unescapeJsonString).orElse("");
        String ingredientsJson = extractString(draftJson, INGREDIENTS_JSON_PATTERN).map(this::unescapeJsonString).orElse("");

        List<String> ingredients = new ArrayList<>();
        if (StringUtils.hasText(ingredientsJson)) {
            Matcher m = INGREDIENT_NAME_PATTERN.matcher(ingredientsJson);
            while (m.find() && ingredients.size() < 6) {
                String v = m.group(1);
                if (StringUtils.hasText(v)) {
                    ingredients.add(v.trim());
                }
            }
        }

        return new DraftInfo(name, summary, ingredients);
    }

    private String buildPrompt(DraftInfo info) {
        String name = StringUtils.hasText(info.name()) ? info.name().trim() : "美食";
        StringBuilder sb = new StringBuilder(256);
        sb.append("专业美食摄影，").append(name);
        if (!info.ingredients().isEmpty()) {
            sb.append("，主要食材：").append(String.join("、", info.ingredients()));
        }
        sb.append("，摆盘精致，浅景深虚化背景，自然侧光，蒸汽升腾，光泽诱人，米其林餐厅风格，8K高清，适合作为食谱封面图");
        if (StringUtils.hasText(info.summary())) {
            sb.append("，特点：").append(info.summary().trim()).append("，食欲感强");
        }
        return sb.toString();
    }

    private Optional<String> extractString(String json, Pattern pattern) {
        Matcher m = pattern.matcher(json);
        if (!m.find()) {
            return Optional.empty();
        }
        return Optional.ofNullable(m.group(1));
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

    private record DraftInfo(String name, String summary, List<String> ingredients) {
    }

    private record ImageBytes(byte[] bytes, String contentType, String ext) {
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

