package com.weftiq.core.channel;

import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.OutboundMessage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 社区版内置的网站访客端渠道适配器，通过实时事件总线将回复消息推送至访客 WebSocket。
 */
public class WebWidgetChannelAdapter implements ChannelAdapter {

    private final RealtimeEventPublisher eventPublisher;

    public WebWidgetChannelAdapter(RealtimeEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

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
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", String.valueOf(message.messageId()));
        data.put("conversationId", String.valueOf(message.conversationId()));
        data.put("senderType", message.senderType().name().toLowerCase());
        data.put("senderId", message.senderId() != null ? String.valueOf(message.senderId()) : null);
        data.put("msgType", message.msgType().name().toLowerCase());
        data.put("content", message.content());
        data.put("payload", message.payload());
        data.put("deliveryStatus", "sent");
        if (message.channelMeta() != null) {
            if (message.channelMeta().containsKey("seq")) {
                data.put("seq", message.channelMeta().get("seq"));
            }
            if (message.channelMeta().containsKey("createdAt")) {
                data.put("createdAt", message.channelMeta().get("createdAt"));
            }
        }
        eventPublisher.publishToVisitor(
                message.channelId(),
                message.externalUserId(),
                new RealtimeEvent("message.created", data)
        );
        return DeliveryResult.ok();
    }
}
