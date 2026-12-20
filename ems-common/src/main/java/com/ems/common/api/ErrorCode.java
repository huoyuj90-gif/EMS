package com.ems.common.api;

import lombok.Getter;

/**
 * 错误码枚举。code 与 HTTP 状态码保持一致，0 表示成功。
 */
@Getter
public enum ErrorCode {

    OK(0, "ok"),
    BAD_REQUEST(400, "参数或状态非法"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无操作权限"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "数据冲突，请刷新后重试"),
    INTERNAL_ERROR(500, "服务异常，请稍后重试");

    private final int code;
    private final String defaultMessage;

    ErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }
}
