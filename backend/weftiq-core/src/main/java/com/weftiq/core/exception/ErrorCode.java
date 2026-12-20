package com.weftiq.core.exception;

/**
 * 系统统一业务错误码枚举。
 */
public enum ErrorCode {
    BAD_REQUEST("BAD_REQUEST", 400, "请求参数不合法"),
    VALIDATION_ERROR("VALIDATION_ERROR", 400, "参数校验未通过"),
    NOT_FOUND("NOT_FOUND", 404, "请求的资源不存在"),
    CONFLICT("CONFLICT", 409, "资源已存在或发生冲突"),
    INTERNAL_ERROR("INTERNAL_ERROR", 500, "系统内部异常，请稍后重试"),

    AGENT_NOT_FOUND("AGENT_NOT_FOUND", 404, "坐席账号不存在"),
    AGENT_USERNAME_EXISTS("AGENT_USERNAME_EXISTS", 409, "坐席登录账号已存在"),
    AGENT_EMAIL_EXISTS("AGENT_EMAIL_EXISTS", 409, "坐席邮箱已被占用"),
    AGENT_INVALID_ROLE("AGENT_INVALID_ROLE", 400, "不支持的坐席角色"),
    AGENT_INVALID_STATUS("AGENT_INVALID_STATUS", 400, "不支持的坐席在线状态"),

    CHANNEL_NOT_FOUND("CHANNEL_NOT_FOUND", 404, "渠道配置不存在"),
    CHANNEL_DISABLED("CHANNEL_DISABLED", 403, "当前渠道已停用"),
    CHANNEL_KEY_EXISTS("CHANNEL_KEY_EXISTS", 409, "渠道标识已存在"),
    CHANNEL_INVALID_AI_MODE("CHANNEL_INVALID_AI_MODE", 400, "不支持的 AI 协同模式"),
    CHANNEL_ADAPTER_NOT_FOUND("CHANNEL_ADAPTER_NOT_FOUND", 501, "未找到对应渠道的发送适配器"),

    CONVERSATION_NOT_FOUND("CONVERSATION_NOT_FOUND", 404, "会话不存在"),
    CONVERSATION_CLOSED("CONVERSATION_CLOSED", 409, "会话已关闭，无法继续发送消息"),
    REPLY_WINDOW_EXPIRED("REPLY_WINDOW_EXPIRED", 422, "已超出外部平台允许的回复时间窗口"),
    REPLY_QUOTA_EXCEEDED("REPLY_QUOTA_EXCEEDED", 422, "已用尽外部平台允许的主动回复条数");

    private final String code;
    private final int httpStatus;
    private final String defaultMessage;

    ErrorCode(String code, int httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public String getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
