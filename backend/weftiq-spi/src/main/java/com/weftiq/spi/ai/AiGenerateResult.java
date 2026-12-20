package com.weftiq.spi.ai;

import java.util.List;
import java.util.Map;

/**
 * 统一 AI 推理结果（含 Token 统计、耗时与知识库溯源预留字段）。
 */
public record AiGenerateResult(
        String content,
        String modelName,
        int promptTokens,
        int completionTokens,
        int latencyMs,
        List<Map<String, Object>> citations
) {
}
