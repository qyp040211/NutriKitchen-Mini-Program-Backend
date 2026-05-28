package org.example.back.service.impl;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.CredentialsProviderFactory;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.CannedAccessControlList;
import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.service.FileStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OssFileStorageServiceImpl implements FileStorageService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    @Value("${aliyun.oss.endpoint:}")
    private String endpoint;

    @Value("${aliyun.oss.bucket:}")
    private String bucket;

    @Value("${aliyun.oss.access-key-id:}")
    private String accessKeyId;

    @Value("${aliyun.oss.access-key-secret:}")
    private String accessKeySecret;

    @Value("${aliyun.oss.url-prefix:}")
    private String urlPrefix;

    @Value("${aliyun.oss.max-file-size-mb:10}")
    private Integer maxFileSizeMb;

    @Override
    public UploadResult uploadImage(Long userId, MultipartFile file) {
        validateConfig();
        validateFile(file);
        String objectKey = buildObjectKey(userId, file.getOriginalFilename());
        OSS client = null;
        try (InputStream inputStream = file.getInputStream()) {
            // 关键：使用 V4 签名，必须指定 Region
            com.aliyun.oss.ClientBuilderConfiguration conf = new com.aliyun.oss.ClientBuilderConfiguration();
            conf.setSignatureVersion(com.aliyun.oss.common.comm.SignVersion.V4);

            // 关键：指定 Region ID，广州是 cn-guangzhou
            String region = "cn-guangzhou";

            // 新版 SDK 方式：使用 CredentialsProvider 并指定 Region
            com.aliyun.oss.common.auth.DefaultCredentialProvider credentialsProvider =
                    new com.aliyun.oss.common.auth.DefaultCredentialProvider(accessKeyId, accessKeySecret);

            client = OSSClientBuilder.create()
                    .endpoint(endpoint)
                    .credentialsProvider(credentialsProvider)
                    .clientConfiguration(conf)
                    .region(region)  // 关键：指定 Region
                    .build();

            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(file.getSize());
            metadata.setContentType(file.getContentType());
            client.putObject(bucket, objectKey, inputStream, metadata);
            client.setObjectAcl(bucket, objectKey, CannedAccessControlList.PublicRead);

            return new UploadResult(objectKey, buildUrl(objectKey), file.getSize(), file.getContentType());
        } catch (Exception e) {
            throw new BizException(ResultCode.OSS_UPLOAD_FAILED, "上传失败: " + e.getMessage());
        } finally {
            if (client != null) {
                client.shutdown();
            }
        }
    }

    @Override
    public UploadResult uploadImageBytes(Long userId, byte[] data, String contentType, String filenameExt) {
        validateConfig();
        validateBytes(data, contentType);
        String objectKey = buildObjectKeyByExt(userId, filenameExt);
        OSS client = null;
        try (InputStream inputStream = new ByteArrayInputStream(data)) {
            com.aliyun.oss.ClientBuilderConfiguration conf = new com.aliyun.oss.ClientBuilderConfiguration();
            conf.setSignatureVersion(com.aliyun.oss.common.comm.SignVersion.V4);
            String region = "cn-guangzhou";
            com.aliyun.oss.common.auth.DefaultCredentialProvider credentialsProvider =
                    new com.aliyun.oss.common.auth.DefaultCredentialProvider(accessKeyId, accessKeySecret);
            client = OSSClientBuilder.create()
                    .endpoint(endpoint)
                    .credentialsProvider(credentialsProvider)
                    .clientConfiguration(conf)
                    .region(region)
                    .build();
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(data.length);
            metadata.setContentType(contentType);
            client.putObject(bucket, objectKey, inputStream, metadata);
            client.setObjectAcl(bucket, objectKey, CannedAccessControlList.PublicRead);
            return new UploadResult(objectKey, buildUrl(objectKey), (long) data.length, contentType);
        } catch (Exception e) {
            throw new BizException(ResultCode.OSS_UPLOAD_FAILED, "上传失败: " + e.getMessage());
        } finally {
            if (client != null) {
                client.shutdown();
            }
        }
    }

    private void validateConfig() {
        if (!StringUtils.hasText(endpoint) || !StringUtils.hasText(bucket)
                || !StringUtils.hasText(accessKeyId) || !StringUtils.hasText(accessKeySecret)) {
            throw new BizException(ResultCode.OSS_CONFIG_INVALID);
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR, "文件不能为空");
        }
        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType) || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new BizException(ResultCode.FILE_TYPE_NOT_SUPPORTED);
        }
        long maxSize = (long) maxFileSizeMb * 1024 * 1024;
        if (file.getSize() > maxSize) {
            throw new BizException(ResultCode.FILE_TOO_LARGE);
        }
    }

    private void validateBytes(byte[] data, String contentType) {
        if (data == null || data.length == 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "图片数据不能为空");
        }
        if (!StringUtils.hasText(contentType) || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new BizException(ResultCode.FILE_TYPE_NOT_SUPPORTED);
        }
        long maxSize = (long) maxFileSizeMb * 1024 * 1024;
        if (data.length > maxSize) {
            throw new BizException(ResultCode.FILE_TOO_LARGE);
        }
    }

    private String buildObjectKey(Long userId, String originalFilename) {
        String ext = "";
        if (StringUtils.hasText(originalFilename)) {
            int idx = originalFilename.lastIndexOf('.');
            if (idx >= 0 && idx < originalFilename.length() - 1) {
                ext = originalFilename.substring(idx).toLowerCase(Locale.ROOT);
            }
        }
        String datePath = LocalDate.now().format(DATE_FORMATTER);
        return "images/" + datePath + "/u" + userId + "_" + UUID.randomUUID().toString().replace("-", "") + ext;
    }

    private String buildObjectKeyByExt(Long userId, String filenameExt) {
        String ext = "";
        if (StringUtils.hasText(filenameExt)) {
            ext = filenameExt.trim().toLowerCase(Locale.ROOT);
            if (!ext.startsWith(".")) {
                ext = "." + ext;
            }
            if (ext.length() > 10) {
                ext = "";
            }
        }
        String datePath = LocalDate.now().format(DATE_FORMATTER);
        return "images/" + datePath + "/u" + userId + "_" + UUID.randomUUID().toString().replace("-", "") + ext;
    }

    private String buildUrl(String objectKey) {
        if (StringUtils.hasText(urlPrefix)) {
            String base = urlPrefix.endsWith("/") ? urlPrefix : urlPrefix + "/";
            return base + objectKey;
        }
        String ep = endpoint;
        if (ep.startsWith("http://")) {
            ep = ep.substring(7);
        } else if (ep.startsWith("https://")) {
            ep = ep.substring(8);
        }
        return "https://" + bucket + "." + ep + "/" + objectKey;
    }
}
