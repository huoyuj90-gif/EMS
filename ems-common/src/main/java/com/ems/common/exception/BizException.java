package com.ems.common.exception;

import com.ems.common.api.ErrorCode;
import lombok.Getter;

/**
 * 业务异常。由 GlobalExceptionHandler 转为统一响应体，HTTP 状态码与 code 一致。
 * data 用于携带前端需要的冲突摘要（如 409 报修冲突时返回已有工单信息）。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;
    private final transient Object data;

    public BizException(ErrorCode errorCode) {
        this(errorCode.getCode(), errorCode.getDefaultMessage(), null);
    }

    public BizException(ErrorCode errorCode, String message) {
        this(errorCode.getCode(), message, null);
    }

    public BizException(ErrorCode errorCode, String message, Object data) {
        this(errorCode.getCode(), message, data);
    }

    public BizException(int code, String message) {
        this(code, message, null);
    }

    public BizException(int code, String message, Object data) {
        super(message);
        this.code = code;
        this.data = data;
    }
}
