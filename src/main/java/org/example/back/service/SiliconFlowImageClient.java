package org.example.back.service;

import java.util.List;

public interface SiliconFlowImageClient {

    ImageGenerationResult generate(String prompt,
                                  String negativePrompt,
                                  String imageSize,
                                  Integer batchSize,
                                  Double guidanceScale,
                                  Integer numInferenceSteps,
                                  Long seed);

    record ImageGenerationResult(List<String> images, String traceId, String rawResponse) {
    }
}

