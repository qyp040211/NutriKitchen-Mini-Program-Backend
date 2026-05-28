package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.service.FileStorageService;
import org.example.back.util.AuthContext;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {

    private final FileStorageService fileStorageService;

    @PostMapping("/upload-image")
    public Result<UploadResp> uploadImage(HttpServletRequest request, @RequestParam("file") MultipartFile file) {
        Long userId = AuthContext.requireUserId(request);
        FileStorageService.UploadResult result = fileStorageService.uploadImage(userId, file);
        return Result.ok(UploadResp.builder()
                .objectKey(result.objectKey())
                .url(result.url())
                .size(result.size())
                .contentType(result.contentType())
                .build());
    }

    @Getter
    @Builder
    public static class UploadResp {
        private String objectKey;
        private String url;
        private Long size;
        private String contentType;
    }
}
