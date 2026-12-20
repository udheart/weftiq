package com.weftiq.core.ai;

/**
 * 入站访客消息触发 AI 自动接待的回调契约（解耦消息入站服务与 AI 异步推理编排）。
 */
public interface AiAutoReplyTrigger {

    boolean isAiAutoReplyEnabled();

    void onVisitorMessageReceived(Long conversationId, Long triggerMessageId);
}
