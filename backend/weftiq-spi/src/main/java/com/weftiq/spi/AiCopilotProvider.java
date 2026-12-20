package com.weftiq.spi;

import com.weftiq.spi.ai.AiGenerateRequest;
import com.weftiq.spi.ai.AiGenerateResult;
import java.util.function.Consumer;

/**
 * AI 问答与坐席副驾驶能力扩展点（支持同步推理与流式逐字输出）。
 */
public interface AiCopilotProvider {

    String getProviderId();

    String getDisplayName();

    boolean isEnabled();

    /**
     * 同步生成完整回复（适用于自动接待等后台推理场景）。
     */
    AiGenerateResult generate(AiGenerateRequest request);

    /**
     * 流式生成回复并通过回调实时推送增量片段（适用于坐席 Copilot SSE 逐字输出）。
     */
    default AiGenerateResult generateStream(AiGenerateRequest request, Consumer<String> deltaConsumer) {
        AiGenerateResult result = generate(request);
        if (result.content() != null && !result.content().isEmpty() && deltaConsumer != null) {
            deltaConsumer.accept(result.content());
        }
        return result;
    }
}
