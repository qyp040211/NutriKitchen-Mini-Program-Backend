package org.example.back.common;

import lombok.Getter;

@Getter
public enum ResultCode {

    SUCCESS(200, "success"),

    // Auth
    AUTH_INVALID_OPENID(40001, "virtualOpenid 格式不合法"),
    AUTH_TOKEN_MISSING(40100, "缺少 Authorization Header"),
    AUTH_TOKEN_INVALID(40101, "token 无效或已过期"),
    AUTH_FORBIDDEN(40300, "权限不足"),

    // Common
    PARAM_ERROR(40002, "参数错误"),
    FILE_TYPE_NOT_SUPPORTED(40003, "文件类型不支持"),
    FILE_TOO_LARGE(40004, "文件大小超限"),
    OSS_CONFIG_INVALID(50001, "OSS 配置无效"),
    OSS_UPLOAD_FAILED(50002, "OSS 上传失败"),
    RATE_LIMITED(42900, "请求过于频繁"),
    CONFLICT(40900, "资源冲突"),
    NOT_FOUND(40400, "资源不存在"),
    SERVER_ERROR(50000, "服务器内部错误");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
