package org.example.back.service;

import java.util.List;

public interface AiImageService {

    AiImageResult generateCover(Long userId, String recipeDraftJson, Long seed, Double guidanceScale, Integer batchSize, String imageSize);

    record AiImageResult(String coverUrl, List<String> batchUrls) {
    }
}

