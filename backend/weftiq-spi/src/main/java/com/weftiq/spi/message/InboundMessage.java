package com.weftiq.spi.message;

import java.time.Instant;
import java.util.Map;

/**
 * 标准化入站消息对象，各渠道适配器完成协议解析后统一传入核心业务流水线。
 */
public record InboundMessage(
        Long channelId,
        String channelType,
        String externalUserId,
        String externalConversationId,
        String externalMsgId,
        String clientMsgId,
        MessageType msgType,
        String content,
        MessagePayload payload,
        ReplyWindowPolicy replyWindow,
        VisitorSnapshot visitor,
        Map<String, Object> channelMeta,
        Instant occurredAt
) {
}
