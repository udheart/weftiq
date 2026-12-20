package com.weftiq.core.messaging;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.entity.VisitorIdentityEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.message.CardPayload;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.EventPayload;
import com.weftiq.spi.message.FilePayload;
import com.weftiq.spi.message.ImagePayload;
import com.weftiq.spi.message.MessagePayload;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.OutboundMessage;
import com.weftiq.spi.message.SenderType;
import com.weftiq.spi.message.TextPayload;
import com.weftiq.spi.message.VideoPayload;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 全渠道统一出站消息发送服务。
 * 采用“短事务落库(pending) -> 事务外路由至渠道适配器投递 -> 短事务回写投递状态”模式，
 * 避免调用外部平台慢接口时长时间占用数据库连接与行锁。
 */
public class OutboundMessageService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final AgentMapper agentMapper;
    private final ChannelMapper channelMapper;
    private final VisitorIdentityMapper visitorIdentityMapper;
    private final Map<String, ChannelAdapter> adapterMap;
    private final RealtimeEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public OutboundMessageService(
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            AgentMapper agentMapper,
            ChannelMapper channelMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            List<ChannelAdapter> channelAdapters,
            RealtimeEventPublisher eventPublisher,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.agentMapper = agentMapper;
        this.channelMapper = channelMapper;
        this.visitorIdentityMapper = visitorIdentityMapper;
        this.adapterMap = channelAdapters.stream()
                .filter(ChannelAdapter::isEnabled)
                .collect(Collectors.toMap(ChannelAdapter::getChannelType, Function.identity(), (a, b) -> b));
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    public MessageEntity sendFromAgent(SendAgentMessageCommand command) {
        PreparedOutbound prepared = transactionTemplate.execute(status -> prepareAgentOutbound(command));
        if (prepared.deduplicated()) {
            return prepared.message();
        }
        return deliverAndPublish(prepared, false);
    }

    /**
     * 对发送失败的出站消息执行原地重试（沿用原消息 ID 与 seq，不产生重复记录）。
     */
    public MessageEntity retryMessage(Long conversationId, Long messageId, Long agentId) {
        PreparedOutbound prepared = transactionTemplate.execute(
                status -> prepareRetryOutbound(conversationId, messageId, agentId)
        );
        return deliverAndPublish(prepared, true);
    }

    /**
     * 以 AI 助手身份发送回复并走统一出站通道投递至访客端。
     * 当 requireBotStatus 为 true 且会话在推理期间已被人工接管或关闭时，安全放弃发送并返回 empty。
     */
    public Optional<MessageEntity> sendFromAi(SendAiMessageCommand command) {
        PreparedOutbound prepared = transactionTemplate.execute(status -> prepareAiOutbound(command));
        if (prepared == null) {
            return Optional.empty();
        }
        return Optional.of(deliverAndPublish(prepared, false));
    }

    private MessageEntity deliverAndPublish(PreparedOutbound prepared, boolean retry) {
        ChannelAdapter adapter = adapterMap.get(prepared.channel().getChannelType());
        DeliveryResult deliveryResult;
        if (adapter == null) {
            deliveryResult = DeliveryResult.failed(
                    ErrorCode.CHANNEL_ADAPTER_NOT_FOUND.getCode(),
                    ErrorCode.CHANNEL_ADAPTER_NOT_FOUND.getDefaultMessage(),
                    false
            );
        } else {
            try {
                deliveryResult = adapter.send(prepared.outboundMessage());
            } catch (Exception ex) {
                deliveryResult = DeliveryResult.failed("ADAPTER_ERROR", "渠道投递异常: " + ex.getMessage(), true);
            }
        }

        DeliveryResult finalResult = deliveryResult;
        CompletedOutbound completed = transactionTemplate.execute(
                status -> completeDelivery(prepared.conversation().getId(), prepared.message().getId(), finalResult)
        );

        Long assigneeAgentId = completed.conversation().getAssigneeAgentId();
        eventPublisher.publishToAgents(
                assigneeAgentId,
                new RealtimeEvent("conversation.updated", RealtimeEventPayloads.toConversationPayload(completed.conversation()))
        );
        if (!retry) {
            eventPublisher.publishToAgents(
                    assigneeAgentId,
                    new RealtimeEvent("message.created", RealtimeEventPayloads.toMessagePayload(completed.message()))
            );
        }
        eventPublisher.publishToAgents(
                assigneeAgentId,
                new RealtimeEvent("message.status_updated", RealtimeEventPayloads.toStatusPayload(completed.message()))
        );

        return completed.message();
    }

    private PreparedOutbound prepareAgentOutbound(SendAgentMessageCommand command) {
        AgentEntity agent = agentMapper.selectById(command.agentId());
        if (agent == null) {
            throw new WeftiqException(ErrorCode.AGENT_NOT_FOUND, "坐席账号不存在: " + command.agentId());
        }

        ConversationEntity lockedConv = conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getId, command.conversationId())
                        .last("FOR UPDATE")
        );
        if (lockedConv == null) {
            throw new WeftiqException(ErrorCode.CONVERSATION_NOT_FOUND, "会话不存在: " + command.conversationId());
        }
        if ("closed".equals(lockedConv.getStatus()) || "resolved".equals(lockedConv.getStatus())) {
            throw new WeftiqException(ErrorCode.CONVERSATION_CLOSED);
        }

        LocalDateTime now = LocalDateTime.now();
        if (lockedConv.getReplyDeadlineAt() != null && now.isAfter(lockedConv.getReplyDeadlineAt())) {
            throw new WeftiqException(ErrorCode.REPLY_WINDOW_EXPIRED);
        }
        if (lockedConv.getReplyQuotaRemaining() != null && lockedConv.getReplyQuotaRemaining() <= 0) {
            throw new WeftiqException(ErrorCode.REPLY_QUOTA_EXCEEDED);
        }

        String clientMsgId = normalizeBlankToNull(command.clientMsgId());
        if (clientMsgId != null) {
            MessageEntity existing = messageMapper.selectOne(
                    new LambdaQueryWrapper<MessageEntity>()
                            .eq(MessageEntity::getConversationId, lockedConv.getId())
                            .eq(MessageEntity::getClientMsgId, clientMsgId)
            );
            if (existing != null) {
                return new PreparedOutbound(lockedConv, null, existing, null, true);
            }
        }

        ChannelEntity channel = channelMapper.selectById(lockedConv.getChannelId());
        if (channel == null) {
            throw new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND);
        }
        if (!Boolean.TRUE.equals(channel.getEnabled())) {
            throw new WeftiqException(ErrorCode.CHANNEL_DISABLED);
        }

        VisitorIdentityEntity identity = visitorIdentityMapper.selectOne(
                new LambdaQueryWrapper<VisitorIdentityEntity>()
                        .eq(VisitorIdentityEntity::getChannelId, channel.getId())
                        .eq(VisitorIdentityEntity::getVisitorId, lockedConv.getVisitorId())
                        .last("LIMIT 1")
        );

        MessageType msgType = command.msgType() != null ? command.msgType() : MessageType.TEXT;
        MessagePayload payload = command.payload() != null ? command.payload() : new TextPayload(command.content());
        long nextSeq = (lockedConv.getLastSeq() != null ? lockedConv.getLastSeq() : 0L) + 1L;

        MessageEntity message = new MessageEntity();
        message.setConversationId(lockedConv.getId());
        message.setSeq(nextSeq);
        message.setClientMsgId(clientMsgId);
        message.setSenderType("agent");
        message.setSenderId(agent.getId());
        message.setVisibility("public");
        message.setMsgType(msgType.name().toLowerCase());
        message.setContent(command.content());
        message.setPayload(objectMapper.convertValue(payload, MAP_TYPE));
        message.setDeliveryStatus("pending");
        messageMapper.insert(message);

        // 坐席直接回复排队中或 AI 接待中的会话时，自动接管为人工接待
        if ("queued".equals(lockedConv.getStatus())
                || "bot".equals(lockedConv.getStatus())
                || lockedConv.getAssigneeAgentId() == null) {
            lockedConv.setAssigneeAgentId(agent.getId());
            lockedConv.setStatus("open");
            lockedConv.setHandlingMode("human");
        }
        if (lockedConv.getFirstResponseAt() == null) {
            lockedConv.setFirstResponseAt(message.getCreatedAt() != null ? message.getCreatedAt() : now);
        }
        lockedConv.setLastSeq(nextSeq);
        lockedConv.setLastMessageId(message.getId());
        lockedConv.setLastMessagePreview(buildPreview(msgType, command.content()));
        lockedConv.setLastMessageAt(message.getCreatedAt() != null ? message.getCreatedAt() : now);
        lockedConv.setUnreadAgentCount(0);
        lockedConv.setUnreadVisitorCount((lockedConv.getUnreadVisitorCount() != null ? lockedConv.getUnreadVisitorCount() : 0) + 1);
        conversationMapper.updateById(lockedConv);

        Map<String, Object> channelMeta = identity != null && identity.getMeta() != null
                ? new LinkedHashMap<>(identity.getMeta())
                : new LinkedHashMap<>();
        channelMeta.put("seq", nextSeq);
        channelMeta.put("createdAt", message.getCreatedAt());

        OutboundMessage outbound = new OutboundMessage(
                message.getId(),
                lockedConv.getId(),
                channel.getId(),
                channel.getChannelType(),
                identity != null ? identity.getExternalUid() : null,
                lockedConv.getExternalConversationId(),
                SenderType.AGENT,
                agent.getId(),
                msgType,
                command.content(),
                payload,
                channelMeta
        );

        return new PreparedOutbound(lockedConv, channel, message, outbound, false);
    }

    private PreparedOutbound prepareAiOutbound(SendAiMessageCommand command) {
        ConversationEntity lockedConv = conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getId, command.conversationId())
                        .last("FOR UPDATE")
        );
        if (lockedConv == null || "closed".equals(lockedConv.getStatus()) || "resolved".equals(lockedConv.getStatus())) {
            return null;
        }
        if (command.requireBotStatus() && !"bot".equals(lockedConv.getStatus())) {
            return null;
        }

        LocalDateTime now = LocalDateTime.now();
        if (lockedConv.getReplyDeadlineAt() != null && now.isAfter(lockedConv.getReplyDeadlineAt())) {
            return null;
        }
        if (lockedConv.getReplyQuotaRemaining() != null && lockedConv.getReplyQuotaRemaining() <= 0) {
            return null;
        }

        ChannelEntity channel = channelMapper.selectById(lockedConv.getChannelId());
        if (channel == null || !Boolean.TRUE.equals(channel.getEnabled())) {
            return null;
        }

        VisitorIdentityEntity identity = visitorIdentityMapper.selectOne(
                new LambdaQueryWrapper<VisitorIdentityEntity>()
                        .eq(VisitorIdentityEntity::getChannelId, channel.getId())
                        .eq(VisitorIdentityEntity::getVisitorId, lockedConv.getVisitorId())
                        .last("LIMIT 1")
        );

        String trimmedContent = command.content().trim();
        TextPayload payload = new TextPayload(trimmedContent);
        long nextSeq = (lockedConv.getLastSeq() != null ? lockedConv.getLastSeq() : 0L) + 1L;

        MessageEntity message = new MessageEntity();
        message.setConversationId(lockedConv.getId());
        message.setSeq(nextSeq);
        message.setSenderType("ai");
        message.setSenderId(null);
        message.setVisibility("public");
        message.setMsgType("text");
        message.setContent(trimmedContent);
        message.setPayload(objectMapper.convertValue(payload, MAP_TYPE));
        message.setDeliveryStatus("pending");
        messageMapper.insert(message);

        if (lockedConv.getFirstResponseAt() == null) {
            lockedConv.setFirstResponseAt(message.getCreatedAt() != null ? message.getCreatedAt() : now);
        }
        lockedConv.setLastSeq(nextSeq);
        lockedConv.setLastMessageId(message.getId());
        lockedConv.setLastMessagePreview(buildPreview(MessageType.TEXT, trimmedContent));
        lockedConv.setLastMessageAt(message.getCreatedAt() != null ? message.getCreatedAt() : now);
        lockedConv.setUnreadVisitorCount((lockedConv.getUnreadVisitorCount() != null ? lockedConv.getUnreadVisitorCount() : 0) + 1);
        conversationMapper.updateById(lockedConv);

        Map<String, Object> channelMeta = identity != null && identity.getMeta() != null
                ? new LinkedHashMap<>(identity.getMeta())
                : new LinkedHashMap<>();
        channelMeta.put("seq", nextSeq);
        channelMeta.put("createdAt", message.getCreatedAt());

        OutboundMessage outbound = new OutboundMessage(
                message.getId(),
                lockedConv.getId(),
                channel.getId(),
                channel.getChannelType(),
                identity != null ? identity.getExternalUid() : null,
                lockedConv.getExternalConversationId(),
                SenderType.AI,
                null,
                MessageType.TEXT,
                trimmedContent,
                payload,
                channelMeta
        );

        return new PreparedOutbound(lockedConv, channel, message, outbound, false);
    }

    private PreparedOutbound prepareRetryOutbound(Long conversationId, Long messageId, Long agentId) {
        AgentEntity agent = agentMapper.selectById(agentId);
        if (agent == null) {
            throw new WeftiqException(ErrorCode.AGENT_NOT_FOUND, "坐席账号不存在: " + agentId);
        }

        ConversationEntity lockedConv = conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getId, conversationId)
                        .last("FOR UPDATE")
        );
        if (lockedConv == null) {
            throw new WeftiqException(ErrorCode.CONVERSATION_NOT_FOUND, "会话不存在: " + conversationId);
        }
        if ("closed".equals(lockedConv.getStatus()) || "resolved".equals(lockedConv.getStatus())) {
            throw new WeftiqException(ErrorCode.CONVERSATION_CLOSED);
        }

        LocalDateTime now = LocalDateTime.now();
        if (lockedConv.getReplyDeadlineAt() != null && now.isAfter(lockedConv.getReplyDeadlineAt())) {
            throw new WeftiqException(ErrorCode.REPLY_WINDOW_EXPIRED);
        }
        if (lockedConv.getReplyQuotaRemaining() != null && lockedConv.getReplyQuotaRemaining() <= 0) {
            throw new WeftiqException(ErrorCode.REPLY_QUOTA_EXCEEDED);
        }

        MessageEntity message = messageMapper.selectById(messageId);
        if (message == null || !conversationId.equals(message.getConversationId())) {
            throw new WeftiqException(ErrorCode.MESSAGE_NOT_FOUND, "消息不存在: " + messageId);
        }
        if (!"failed".equals(message.getDeliveryStatus())
                || (!"agent".equals(message.getSenderType()) && !"ai".equals(message.getSenderType()))) {
            throw new WeftiqException(ErrorCode.MESSAGE_RETRY_NOT_ALLOWED);
        }

        ChannelEntity channel = channelMapper.selectById(lockedConv.getChannelId());
        if (channel == null) {
            throw new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND);
        }
        if (!Boolean.TRUE.equals(channel.getEnabled())) {
            throw new WeftiqException(ErrorCode.CHANNEL_DISABLED);
        }

        VisitorIdentityEntity identity = visitorIdentityMapper.selectOne(
                new LambdaQueryWrapper<VisitorIdentityEntity>()
                        .eq(VisitorIdentityEntity::getChannelId, channel.getId())
                        .eq(VisitorIdentityEntity::getVisitorId, lockedConv.getVisitorId())
                        .last("LIMIT 1")
        );

        message.setDeliveryStatus("pending");
        message.setFailureReason(null);
        messageMapper.updateById(message);

        MessageType msgType = parseMessageType(message.getMsgType());
        MessagePayload payload = reconstructPayload(msgType, message.getPayload(), message.getContent());
        SenderType senderType = "ai".equals(message.getSenderType()) ? SenderType.AI : SenderType.AGENT;

        Map<String, Object> channelMeta = identity != null && identity.getMeta() != null
                ? new LinkedHashMap<>(identity.getMeta())
                : new LinkedHashMap<>();
        channelMeta.put("seq", message.getSeq());
        channelMeta.put("createdAt", message.getCreatedAt());

        OutboundMessage outbound = new OutboundMessage(
                message.getId(),
                lockedConv.getId(),
                channel.getId(),
                channel.getChannelType(),
                identity != null ? identity.getExternalUid() : null,
                lockedConv.getExternalConversationId(),
                senderType,
                message.getSenderId(),
                msgType,
                message.getContent(),
                payload,
                channelMeta
        );

        return new PreparedOutbound(lockedConv, channel, message, outbound, false);
    }

    private MessageType parseMessageType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return MessageType.TEXT;
        }
        try {
            return MessageType.valueOf(rawType.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return MessageType.TEXT;
        }
    }

    private MessagePayload reconstructPayload(MessageType msgType, Map<String, Object> payloadMap, String content) {
        if (payloadMap == null || payloadMap.isEmpty()) {
            return new TextPayload(content != null ? content : "");
        }
        try {
            return switch (msgType) {
                case IMAGE -> objectMapper.convertValue(payloadMap, ImagePayload.class);
                case FILE -> objectMapper.convertValue(payloadMap, FilePayload.class);
                case VIDEO -> objectMapper.convertValue(payloadMap, VideoPayload.class);
                case CARD -> objectMapper.convertValue(payloadMap, CardPayload.class);
                case EVENT -> objectMapper.convertValue(payloadMap, EventPayload.class);
                case TEXT -> objectMapper.convertValue(payloadMap, TextPayload.class);
            };
        } catch (IllegalArgumentException ex) {
            return new TextPayload(content != null ? content : "");
        }
    }

    private CompletedOutbound completeDelivery(Long conversationId, Long messageId, DeliveryResult result) {
        MessageEntity message = messageMapper.selectById(messageId);
        message.setDeliveryStatus(result.success() ? "sent" : "failed");
        if (result.externalMsgId() != null && !result.externalMsgId().isBlank()) {
            message.setExternalMsgId(result.externalMsgId().trim());
        }
        message.setFailureReason(result.success() ? null : result.failureReason());
        messageMapper.updateById(message);

        ConversationEntity conv = conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getId, conversationId)
                        .last("FOR UPDATE")
        );
        if (result.success() && conv.getReplyQuotaRemaining() != null) {
            conv.setReplyQuotaRemaining(Math.max(0, conv.getReplyQuotaRemaining() - 1));
            conversationMapper.updateById(conv);
        }
        return new CompletedOutbound(conv, message);
    }

    private static String buildPreview(MessageType msgType, String content) {
        if (content != null && !content.isBlank()) {
            String trimmed = content.trim();
            return trimmed.length() > 180 ? trimmed.substring(0, 180) : trimmed;
        }
        return switch (msgType) {
            case IMAGE -> "[图片]";
            case FILE -> "[文件]";
            case VIDEO -> "[视频]";
            case CARD -> "[卡片消息]";
            case EVENT -> "[系统事件]";
            case TEXT -> "";
        };
    }

    private static String normalizeBlankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record SendAgentMessageCommand(
            Long conversationId,
            Long agentId,
            String clientMsgId,
            MessageType msgType,
            String content,
            MessagePayload payload
    ) {
    }

    public record SendAiMessageCommand(
            Long conversationId,
            String content,
            boolean requireBotStatus
    ) {
    }

    private record PreparedOutbound(
            ConversationEntity conversation,
            ChannelEntity channel,
            MessageEntity message,
            OutboundMessage outboundMessage,
            boolean deduplicated
    ) {
    }

    private record CompletedOutbound(
            ConversationEntity conversation,
            MessageEntity message
    ) {
    }
}
