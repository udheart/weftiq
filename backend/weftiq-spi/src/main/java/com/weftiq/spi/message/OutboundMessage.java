package com.weftiq.spi.message;

import java.util.Map;

/**
 * 标准化出站消息对象，由坐席或 AI 触发并路由至目标渠道适配器投递。
 */
public record OutboundMessage(
        Long messageId,
        Long conversationId,
        Long channelId,
        String channelType,
        String externalUserId,
        String externalConversationId,
        SenderType senderType,
        Long senderId,
        MessageType msgType,
        String content,
        MessagePayload payload,
        Map<String, Object> channelMeta
) {
}
