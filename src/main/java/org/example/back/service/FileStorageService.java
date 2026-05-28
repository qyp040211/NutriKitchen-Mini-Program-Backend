package org.example.back.service;

import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {

    UploadResult uploadImage(Long userId, MultipartFile file);

    UploadResult uploadImageBytes(Long userId, byte[] data, String contentType, String filenameExt);

    record UploadResult(String objectKey, String url, Long size, String contentType) {
    }
}
