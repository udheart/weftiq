package com.weftiq.spi;

/**
 * Extension point for AI Q&A and agent copilot providers.
 */
public interface AiCopilotProvider {

    String getProviderId();

    String getDisplayName();

    boolean isEnabled();
}
