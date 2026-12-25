package com.weftiq.core.messaging;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.ai.AiAutoReplyTrigger;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.entity.VisitorEntity;
import com.weftiq.core.persistence.entity.VisitorIdentityEntity;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.core.persistence.mapper.VisitorMapper;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.message.InboundMessage;
import com.weftiq.spi.message.MessagePayload;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.ReplyWindowPolicy;
import com.weftiq.spi.message.VisitorSnapshot;
import com.weftiq.spi.routing.ConversationRoutingStrategy;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 全渠道统一入站消息处理服务。
 * 负责渠道校验、访客建档、活跃会话路由、幂等防重、序号落库与事务提交后的实时事件推送。
 */
public class InboundMessageService {

    private static final List<String> ACTIVE_STATUSES = List.of("bot", "queued", "open");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ChannelMapper channelMapper;
    private final VisitorMapper visitorMapper;
    private final VisitorIdentityMapper visitorIdentityMapper;
    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final ConversationRoutingStrategy routingStrategy;
    private final RealtimeEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final AiAutoReplyTrigger aiAutoReplyTrigger;

    public InboundMessageService(
            ChannelMapper channelMapper,
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            ConversationRoutingStrategy routingStrategy,
            RealtimeEventPublisher eventPublisher,
            ObjectMapper objectMapper
    ) {
        this(
                channelMapper,
                visitorMapper,
                visitorIdentityMapper,
                conversationMapper,
                messageMapper,
                routingStrategy,
                eventPublisher,
                objectMapper,
                null
        );
    }

    public InboundMessageService(
            ChannelMapper channelMapper,
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            ConversationRoutingStrategy routingStrategy,
            RealtimeEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            AiAutoReplyTrigger aiAutoReplyTrigger
    ) {
        this.channelMapper = channelMapper;
        this.visitorMapper = visitorMapper;
        this.visitorIdentityMapper = visitorIdentityMapper;
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.routingStrategy = routingStrategy;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.aiAutoReplyTrigger = aiAutoReplyTrigger;
    }

    @Transactional
    public InboundReceiveResult receive(InboundMessage inbound) {
        ChannelEntity channel = channelMapper.selectById(inbound.channelId());
        if (channel == null) {
            throw new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND, "渠道配置不存在: " + inbound.channelId());
        }
        if (!Boolean.TRUE.equals(channel.getEnabled())) {
            throw new WeftiqException(ErrorCode.CHANNEL_DISABLED);
        }

        LocalDateTime eventTime = toLocalDateTime(inbound.occurredAt());
        VisitorEntity visitor = resolveOrCreateVisitor(channel.getId(), inbound, eventTime);
        // 返回已加行锁的活跃会话（或刚插入且持有隐式排他锁的新会话），保证同会话 seq 严格递增且无并发竞态
        ConversationEntity lockedConv = resolveOrCreateActiveConversation(channel, visitor, inbound);

        MessageEntity duplicate = findDuplicateMessage(lockedConv.getId(), inbound.externalMsgId(), inbound.clientMsgId());
        if (duplicate != null) {
            return new InboundReceiveResult(lockedConv, duplicate, true);
        }

        long nextSeq = (lockedConv.getLastSeq() != null ? lockedConv.getLastSeq() : 0L) + 1L;
        MessageType msgType = inbound.msgType() != null ? inbound.msgType() : MessageType.TEXT;

        MessageEntity message = new MessageEntity();
        message.setConversationId(lockedConv.getId());
        message.setSeq(nextSeq);
        message.setClientMsgId(normalizeBlankToNull(inbound.clientMsgId()));
        message.setExternalMsgId(normalizeBlankToNull(inbound.externalMsgId()));
        message.setSenderType("visitor");
        message.setSenderId(visitor.getId());
        message.setVisibility("public");
        message.setMsgType(msgType.name().toLowerCase());
        message.setContent(inbound.content());
        message.setPayload(toPayloadMap(inbound.payload()));
        message.setDeliveryStatus("sent");
        messageMapper.insert(message);

        lockedConv.setLastSeq(nextSeq);
        lockedConv.setLastMessageId(message.getId());
        lockedConv.setLastMessagePreview(buildPreview(msgType, inbound.content()));
        lockedConv.setLastMessageAt(message.getCreatedAt() != null ? message.getCreatedAt() : eventTime);
        lockedConv.setUnreadAgentCount((lockedConv.getUnreadAgentCount() != null ? lockedConv.getUnreadAgentCount() : 0) + 1);

        ReplyWindowPolicy replyWindow = inbound.replyWindow();
        if (replyWindow != null) {
            if (replyWindow.replyDeadlineAt() != null) {
                lockedConv.setReplyDeadlineAt(toLocalDateTime(replyWindow.replyDeadlineAt()));
            }
            if (replyWindow.replyQuotaRemaining() != null) {
                lockedConv.setReplyQuotaRemaining(replyWindow.replyQuotaRemaining());
            }
        }
        conversationMapper.updateById(lockedConv);

        RealtimeEvent messageEvent = new RealtimeEvent(
                "message.created",
                RealtimeEventPayloads.toMessagePayload(message)
        );
        RealtimeEvent conversationEvent = new RealtimeEvent(
                "conversation.updated",
                RealtimeEventPayloads.toConversationPayload(lockedConv)
        );
        Long assigneeAgentId = lockedConv.getAssigneeAgentId();
        boolean shouldTriggerAutoReply = aiAutoReplyTrigger != null
                && aiAutoReplyTrigger.isAiAutoReplyEnabled()
                && "auto_reply".equals(channel.getAiMode())
                && "bot".equals(lockedConv.getStatus())
                && msgType == MessageType.TEXT
                && isNotBlank(inbound.content());
        Long convId = lockedConv.getId();
        Long msgId = message.getId();

        runAfterCommit(() -> {
            eventPublisher.publishToAgents(assigneeAgentId, conversationEvent);
            eventPublisher.publishToAgents(assigneeAgentId, messageEvent);
            if (shouldTriggerAutoReply) {
                aiAutoReplyTrigger.onVisitorMessageReceived(convId, msgId);
            }
        });

        return new InboundReceiveResult(lockedConv, message, false);
    }

    private VisitorEntity resolveOrCreateVisitor(Long channelId, InboundMessage inbound, LocalDateTime eventTime) {
        String externalUid = inbound.externalUserId().trim();
        VisitorIdentityEntity identity = visitorIdentityMapper.selectOne(
                new LambdaQueryWrapper<VisitorIdentityEntity>()
                        .eq(VisitorIdentityEntity::getChannelId, channelId)
                        .eq(VisitorIdentityEntity::getExternalUid, externalUid)
        );

        if (identity == null) {
            VisitorEntity visitor = new VisitorEntity();
            VisitorSnapshot snapshot = inbound.visitor();
            String suffix = externalUid.length() > 4 ? externalUid.substring(externalUid.length() - 4) : externalUid;
            visitor.setDisplayName(snapshot != null && isNotBlank(snapshot.displayName())
                    ? snapshot.displayName().trim()
                    : "访客 #" + suffix);
            visitor.setAvatarUrl(snapshot != null ? normalizeBlankToNull(snapshot.avatarUrl()) : null);
            visitor.setPhone(snapshot != null ? normalizeBlankToNull(snapshot.phone()) : null);
            visitor.setEmail(snapshot != null ? normalizeBlankToNull(snapshot.email()) : null);
            visitor.setAttributes(snapshot != null && snapshot.attributes() != null
                    ? new LinkedHashMap<>(snapshot.attributes())
                    : new LinkedHashMap<>());
            visitor.setLastSeenAt(eventTime);
            visitorMapper.insert(visitor);

            VisitorIdentityEntity newIdentity = new VisitorIdentityEntity();
            newIdentity.setVisitorId(visitor.getId());
            newIdentity.setChannelId(channelId);
            newIdentity.setExternalUid(externalUid);
            newIdentity.setMeta(inbound.channelMeta() != null
                    ? new LinkedHashMap<>(inbound.channelMeta())
                    : new LinkedHashMap<>());
            try {
                visitorIdentityMapper.insert(newIdentity);
                return visitor;
            } catch (DuplicateKeyException ex) {
                // 并发首次接入撞唯一索引时，清理本事务刚插入的孤儿访客并用当前读回查已提交的身份映射
                visitorMapper.deleteById(visitor.getId());
                identity = visitorIdentityMapper.selectOne(
                        new LambdaQueryWrapper<VisitorIdentityEntity>()
                                .eq(VisitorIdentityEntity::getChannelId, channelId)
                                .eq(VisitorIdentityEntity::getExternalUid, externalUid)
                                .last("FOR SHARE")
                );
                if (identity == null) {
                    throw ex;
                }
            }
        }

        // 对已存在的访客主键加精确行锁（Record Lock），串行化同访客并发入站并绕过 RR 旧快照，避免 conversations 二级索引间隙锁死锁
        VisitorEntity existing = visitorMapper.selectOne(
                new LambdaQueryWrapper<VisitorEntity>()
                        .eq(VisitorEntity::getId, identity.getVisitorId())
                        .last("FOR UPDATE")
        );
        existing.setLastSeenAt(eventTime);
        VisitorSnapshot snapshot = inbound.visitor();
        if (snapshot != null) {
            if (isNotBlank(snapshot.displayName())) {
                existing.setDisplayName(snapshot.displayName().trim());
            }
            if (isNotBlank(snapshot.avatarUrl())) {
                existing.setAvatarUrl(snapshot.avatarUrl().trim());
            }
            if (isNotBlank(snapshot.phone())) {
                existing.setPhone(snapshot.phone().trim());
            }
            if (isNotBlank(snapshot.email())) {
                existing.setEmail(snapshot.email().trim());
            }
            if (snapshot.attributes() != null && !snapshot.attributes().isEmpty()) {
                Map<String, Object> merged = existing.getAttributes() != null
                        ? new LinkedHashMap<>(existing.getAttributes())
                        : new LinkedHashMap<>();
                merged.putAll(snapshot.attributes());
                existing.setAttributes(merged);
            }
        }
        visitorMapper.updateById(existing);

        if (inbound.channelMeta() != null && !inbound.channelMeta().isEmpty()) {
            Map<String, Object> mergedMeta = identity.getMeta() != null
                    ? new LinkedHashMap<>(identity.getMeta())
                    : new LinkedHashMap<>();
            mergedMeta.putAll(inbound.channelMeta());
            identity.setMeta(mergedMeta);
            visitorIdentityMapper.updateById(identity);
        }

        return existing;
    }

    private ConversationEntity resolveOrCreateActiveConversation(
            ChannelEntity channel,
            VisitorEntity visitor,
            InboundMessage inbound
    ) {
        ConversationEntity active = findActiveConversationForUpdate(channel.getId(), visitor.getId());
        if (active != null) {
            return active;
        }

        boolean autoReplyActive = "auto_reply".equals(channel.getAiMode())
                && aiAutoReplyTrigger != null
                && aiAutoReplyTrigger.isAiAutoReplyEnabled();

        ConversationEntity conv = new ConversationEntity();
        conv.setChannelId(channel.getId());
        conv.setVisitorId(visitor.getId());
        conv.setExternalConversationId(normalizeBlankToNull(inbound.externalConversationId()));
        if (autoReplyActive) {
            conv.setAssigneeAgentId(null);
            conv.setStatus("bot");
            conv.setHandlingMode("ai");
        } else {
            Optional<Long> assignedAgentId = routingStrategy.assignAgent(channel.getId(), visitor.getId());
            conv.setAssigneeAgentId(assignedAgentId.orElse(null));
            conv.setStatus(assignedAgentId.isPresent() ? "open" : "queued");
            conv.setHandlingMode("human");
        }
        conv.setPriority(0);
        conv.setTags(new ArrayList<>());
        conv.setLastSeq(0L);
        conv.setUnreadAgentCount(0);
        conv.setUnreadVisitorCount(0);
        try {
            conversationMapper.insert(conv);
            return conv;
        } catch (DuplicateKeyException ex) {
            // 极端并发下撞活跃会话唯一索引时，用当前读复用并锁定胜出事务已创建的活跃会话
            ConversationEntity winner = findActiveConversationForUpdate(channel.getId(), visitor.getId());
            if (winner != null) {
                return winner;
            }
            throw ex;
        }
    }

    private ConversationEntity findActiveConversationForUpdate(Long channelId, Long visitorId) {
        return conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getChannelId, channelId)
                        .eq(ConversationEntity::getVisitorId, visitorId)
                        .in(ConversationEntity::getStatus, ACTIVE_STATUSES)
                        .orderByDesc(ConversationEntity::getCreatedAt)
                        .last("LIMIT 1 FOR UPDATE")
        );
    }

    private MessageEntity findDuplicateMessage(Long conversationId, String externalMsgId, String clientMsgId) {
        String ext = normalizeBlankToNull(externalMsgId);
        if (ext != null) {
            MessageEntity found = messageMapper.selectOne(
                    new LambdaQueryWrapper<MessageEntity>()
                            .eq(MessageEntity::getConversationId, conversationId)
                            .eq(MessageEntity::getExternalMsgId, ext)
            );
            if (found != null) {
                return found;
            }
        }
        String client = normalizeBlankToNull(clientMsgId);
        if (client != null) {
            return messageMapper.selectOne(
                    new LambdaQueryWrapper<MessageEntity>()
                            .eq(MessageEntity::getConversationId, conversationId)
                            .eq(MessageEntity::getClientMsgId, client)
            );
        }
        return null;
    }

    private Map<String, Object> toPayloadMap(MessagePayload payload) {
        if (payload == null) {
            return new LinkedHashMap<>();
        }
        return objectMapper.convertValue(payload, MAP_TYPE);
    }

    private static String buildPreview(MessageType msgType, String content) {
        if (isNotBlank(content)) {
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

    private static LocalDateTime toLocalDateTime(Instant instant) {
        Instant target = instant != null ? instant : Instant.now();
        return LocalDateTime.ofInstant(target, ZoneId.systemDefault());
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String normalizeBlankToNull(String value) {
        return isNotBlank(value) ? value.trim() : null;
    }

    public record InboundReceiveResult(
            ConversationEntity conversation,
            MessageEntity message,
            boolean deduplicated
    ) {
    }
}
