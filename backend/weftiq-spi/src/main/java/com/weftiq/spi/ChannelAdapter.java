package com.weftiq.spi;

/**
 * Extension point for omnichannel connectors (Web Widget, WeCom, Email, WhatsApp, etc.).
 */
public interface ChannelAdapter {

    String getChannelType();

    String getDisplayName();

    boolean isEnabled();
}
