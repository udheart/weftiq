package com.weftiq.core.channel;

import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.OutboundMessage;

public class WebWidgetChannelAdapter implements ChannelAdapter {

    @Override
    public String getChannelType() {
        return "web_widget";
    }

    @Override
    public String getDisplayName() {
        return "Web Widget";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public DeliveryResult send(OutboundMessage message) {
        return DeliveryResult.failed("TRANSPORT_NOT_READY", "WebSocket 消息通道尚未启用", true);
    }
}
