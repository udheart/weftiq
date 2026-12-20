package com.weftiq.spi;

/**
 * AI 问答与坐席副驾驶能力扩展点。
 */
public interface AiCopilotProvider {

    String getProviderId();

    String getDisplayName();

    boolean isEnabled();
}
