package com.weftiq.core.exception;

/**
 * 统一业务异常，携带错误码与对应的 HTTP 状态码。
 * 外部插件或企业版模块可直接传入自定义字符串错误码。
 */
public class WeftiqException extends RuntimeException {

    private final String code;
    private final int httpStatus;

    public WeftiqException(ErrorCode errorCode) {
        this(errorCode.getCode(), errorCode.getHttpStatus(), errorCode.getDefaultMessage(), null);
    }

    public WeftiqException(ErrorCode errorCode, String message) {
        this(errorCode.getCode(), errorCode.getHttpStatus(), message, null);
    }

    public WeftiqException(String code, int httpStatus, String message) {
        this(code, httpStatus, message, null);
    }

    public WeftiqException(String code, int httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public String getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
