package com.weftiq.spi.ai;

/**
 * 传入大模型的单轮上下文消息。
 */
public record AiChatMessage(
        String role,
        String content
) {
}
