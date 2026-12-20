package com.weftiq.core.exception;

/**
 * 系统统一业务错误码枚举。
 */
public enum ErrorCode {
    BAD_REQUEST("BAD_REQUEST", 400, "请求参数不合法"),
    VALIDATION_ERROR("VALIDATION_ERROR", 400, "参数校验未通过"),
    UNAUTHORIZED("UNAUTHORIZED", 401, "未登录或登录态已失效，请重新登录"),
    FORBIDDEN("FORBIDDEN", 403, "当前账号无权执行该操作"),
    NOT_FOUND("NOT_FOUND", 404, "请求的资源不存在"),
    CONFLICT("CONFLICT", 409, "资源已存在或发生冲突"),
    INTERNAL_ERROR("INTERNAL_ERROR", 500, "系统内部异常，请稍后重试"),

    AUTH_INVALID_CREDENTIALS("AUTH_INVALID_CREDENTIALS", 401, "账号或密码错误"),
    AGENT_DISABLED("AGENT_DISABLED", 403, "当前坐席账号已被停用"),
    SYSTEM_ALREADY_INITIALIZED("SYSTEM_ALREADY_INITIALIZED", 409, "系统已完成初始化，请直接登录"),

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
    MESSAGE_NOT_FOUND("MESSAGE_NOT_FOUND", 404, "消息不存在"),
    MESSAGE_RETRY_NOT_ALLOWED("MESSAGE_RETRY_NOT_ALLOWED", 409, "仅发送失败的出站消息支持重试"),
    VISITOR_NOT_FOUND("VISITOR_NOT_FOUND", 404, "访客档案不存在"),
    REPLY_WINDOW_EXPIRED("REPLY_WINDOW_EXPIRED", 422, "已超出外部平台允许的回复时间窗口"),
    REPLY_QUOTA_EXCEEDED("REPLY_QUOTA_EXCEEDED", 422, "已用尽外部平台允许的主动回复条数"),

    AI_NOT_CONFIGURED("AI_NOT_CONFIGURED", 503, "AI 模型尚未启用，请先在配置文件中开启 weftiq.ai.enabled 并填写模型参数"),
    AI_PROVIDER_ERROR("AI_PROVIDER_ERROR", 502, "AI 模型调用失败，请稍后重试或检查模型配置"),
    AI_INTERACTION_NOT_FOUND("AI_INTERACTION_NOT_FOUND", 404, "AI 交互记录不存在"),

    MEDIA_INVALID_TYPE("MEDIA_INVALID_TYPE", 400, "不支持的文件类型"),
    MEDIA_TOO_LARGE("MEDIA_TOO_LARGE", 400, "上传文件体积超出限制"),
    MEDIA_NOT_FOUND("MEDIA_NOT_FOUND", 404, "请求的文件资源不存在"),
    WEBHOOK_SIGNATURE_INVALID("WEBHOOK_SIGNATURE_INVALID", 401, "Webhook 签名校验未通过"),

    QUICK_REPLY_NOT_FOUND("QUICK_REPLY_NOT_FOUND", 404, "快捷回复不存在"),
    QUICK_REPLY_SHORTCUT_EXISTS("QUICK_REPLY_SHORTCUT_EXISTS", 409, "快捷码已存在，请更换其他快捷码");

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
