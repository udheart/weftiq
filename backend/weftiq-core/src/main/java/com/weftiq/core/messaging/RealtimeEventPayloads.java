package com.weftiq.core.messaging;

import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 实时事件下发载荷工厂（统一将雪花主键序列化为字符串，避免前端精度丢失）。
 */
public final class RealtimeEventPayloads {

    private RealtimeEventPayloads() {
    }

    public static MessageEventPayload toMessagePayload(MessageEntity entity) {
        return new MessageEventPayload(
                String.valueOf(entity.getId()),
                String.valueOf(entity.getConversationId()),
                entity.getSeq(),
                entity.getClientMsgId(),
                entity.getExternalMsgId(),
                entity.getSenderType(),
                entity.getSenderId() != null ? String.valueOf(entity.getSenderId()) : null,
                entity.getVisibility(),
                entity.getMsgType(),
                entity.getContent(),
                entity.getPayload(),
                entity.getDeliveryStatus(),
                entity.getFailureReason(),
                entity.getCreatedAt()
        );
    }

    public static ConversationEventPayload toConversationPayload(ConversationEntity entity) {
        return new ConversationEventPayload(
                String.valueOf(entity.getId()),
                String.valueOf(entity.getChannelId()),
                String.valueOf(entity.getVisitorId()),
                entity.getAssigneeAgentId() != null ? String.valueOf(entity.getAssigneeAgentId()) : null,
                entity.getStatus(),
                entity.getHandlingMode(),
                entity.getLastSeq(),
                entity.getLastMessagePreview(),
                entity.getLastMessageAt(),
                entity.getUnreadAgentCount(),
                entity.getUnreadVisitorCount(),
                entity.getReplyDeadlineAt(),
                entity.getReplyQuotaRemaining()
        );
    }

    public static MessageStatusPayload toStatusPayload(MessageEntity entity) {
        return new MessageStatusPayload(
                String.valueOf(entity.getId()),
                String.valueOf(entity.getConversationId()),
                entity.getDeliveryStatus(),
                entity.getExternalMsgId(),
                entity.getFailureReason()
        );
    }

    public record MessageEventPayload(
            String id,
            String conversationId,
            Long seq,
            String clientMsgId,
            String externalMsgId,
            String senderType,
            String senderId,
            String visibility,
            String msgType,
            String content,
            Map<String, Object> payload,
            String deliveryStatus,
            String failureReason,
            LocalDateTime createdAt
    ) {
    }

    public record ConversationEventPayload(
            String id,
            String channelId,
            String visitorId,
            String assigneeAgentId,
            String status,
            String handlingMode,
            Long lastSeq,
            String lastMessagePreview,
            LocalDateTime lastMessageAt,
            Integer unreadAgentCount,
            Integer unreadVisitorCount,
            LocalDateTime replyDeadlineAt,
            Integer replyQuotaRemaining
    ) {
    }

    public record MessageStatusPayload(
            String messageId,
            String conversationId,
            String deliveryStatus,
            String externalMsgId,
            String failureReason
    ) {
    }
}
