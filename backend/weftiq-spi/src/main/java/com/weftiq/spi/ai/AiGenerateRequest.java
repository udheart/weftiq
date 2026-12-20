package com.weftiq.spi.ai;

import java.util.List;

/**
 * 统一 AI 问答与坐席推荐回复推理请求。
 */
public record AiGenerateRequest(
        Long conversationId,
        String mode,
        String systemPrompt,
        List<AiChatMessage> history,
        String userPrompt
) {
}
