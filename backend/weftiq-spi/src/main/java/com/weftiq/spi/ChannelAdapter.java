package com.weftiq.spi;

import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.OutboundMessage;

/**
 * 全渠道接入适配器扩展点（网站访客端、微信、抖音、小红书等）。
 */
public interface ChannelAdapter {

    String getChannelType();

    String getDisplayName();

    boolean isEnabled();

    DeliveryResult send(OutboundMessage message);
}
