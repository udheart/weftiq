package com.weftiq.core.conversation;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.RealtimeEventPayloads;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.entity.VisitorEntity;
import com.weftiq.core.persistence.entity.VisitorIdentityEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.core.persistence.mapper.VisitorMapper;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * 会话与历史消息查询、认领、已读及解决服务。
 */
public class ConversationService {

    private static final List<String> ACTIVE_STATUSES = List.of("bot", "queued", "open");

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final VisitorMapper visitorMapper;
    private final VisitorIdentityMapper visitorIdentityMapper;
    private final ChannelMapper channelMapper;
    private final AgentMapper agentMapper;
    private final RealtimeEventPublisher eventPublisher;

    public ConversationService(
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ChannelMapper channelMapper,
            AgentMapper agentMapper,
            RealtimeEventPublisher eventPublisher
    ) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.visitorMapper = visitorMapper;
        this.visitorIdentityMapper = visitorIdentityMapper;
        this.channelMapper = channelMapper;
        this.agentMapper = agentMapper;
        this.eventPublisher = eventPublisher;
    }

    public List<ConversationSummary> listConversations(String status, Long assigneeAgentId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        LambdaQueryWrapper<ConversationEntity> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(ConversationEntity::getStatus, status.trim());
        }
        if (assigneeAgentId != null) {
            wrapper.eq(ConversationEntity::getAssigneeAgentId, assigneeAgentId);
        }
        wrapper.orderByDesc(ConversationEntity::getLastMessageAt)
                .orderByDesc(ConversationEntity::getCreatedAt)
                .last("LIMIT " + safeLimit);

        List<ConversationEntity> conversations = conversationMapper.selectList(wrapper);
        if (conversations.isEmpty()) {
            return List.of();
        }

        Set<Long> visitorIds = conversations.stream().map(ConversationEntity::getVisitorId).collect(Collectors.toSet());
        Set<Long> channelIds = conversations.stream().map(ConversationEntity::getChannelId).collect(Collectors.toSet());

        Map<Long, VisitorEntity> visitorMap = visitorMapper.selectByIds(visitorIds).stream()
                .collect(Collectors.toMap(VisitorEntity::getId, Function.identity()));
        Map<Long, ChannelEntity> channelMap = channelMapper.selectByIds(channelIds).stream()
                .collect(Collectors.toMap(ChannelEntity::getId, Function.identity()));

        return conversations.stream()
                .map(conv -> new ConversationSummary(
                        conv,
                        visitorMap.get(conv.getVisitorId()),
                        channelMap.get(conv.getChannelId())
                ))
                .toList();
    }

    public List<MessageEntity> listMessages(Long conversationId, Long afterSeq, int limit) {
        ConversationEntity conv = conversationMapper.selectById(conversationId);
        if (conv == null) {
            throw new WeftiqException(ErrorCode.CONVERSATION_NOT_FOUND, "会话不存在: " + conversationId);
        }
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        LambdaQueryWrapper<MessageEntity> wrapper = new LambdaQueryWrapper<MessageEntity>()
                .eq(MessageEntity::getConversationId, conversationId);
        if (afterSeq != null && afterSeq > 0) {
            wrapper.gt(MessageEntity::getSeq, afterSeq);
        }
        wrapper.orderByAsc(MessageEntity::getSeq)
                .last("LIMIT " + safeLimit);
        return messageMapper.selectList(wrapper);
    }

    public Optional<ConversationEntity> findActiveConversationForVisitor(String channelKey, String externalUid) {
        ChannelEntity channel = channelMapper.selectOne(
                new LambdaQueryWrapper<ChannelEntity>().eq(ChannelEntity::getChannelKey, channelKey)
        );
        if (channel == null) {
            throw new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND, "渠道标识不存在: " + channelKey);
        }

        VisitorIdentityEntity identity = visitorIdentityMapper.selectOne(
                new LambdaQueryWrapper<VisitorIdentityEntity>()
                        .eq(VisitorIdentityEntity::getChannelId, channel.getId())
                        .eq(VisitorIdentityEntity::getExternalUid, externalUid)
        );
        if (identity == null) {
            return Optional.empty();
        }

        ConversationEntity active = conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getChannelId, channel.getId())
                        .eq(ConversationEntity::getVisitorId, identity.getVisitorId())
                        .in(ConversationEntity::getStatus, ACTIVE_STATUSES)
                        .orderByDesc(ConversationEntity::getCreatedAt)
                        .last("LIMIT 1")
        );
        return Optional.ofNullable(active);
    }

    @Transactional
    public ConversationEntity assignAgent(Long conversationId, Long agentId) {
        AgentEntity agent = agentMapper.selectById(agentId);
        if (agent == null) {
            throw new WeftiqException(ErrorCode.AGENT_NOT_FOUND, "坐席账号不存在: " + agentId);
        }

        ConversationEntity conv = lockConversation(conversationId);
        conv.setAssigneeAgentId(agentId);
        if ("queued".equals(conv.getStatus()) || "bot".equals(conv.getStatus())) {
            conv.setStatus("open");
        }
        conv.setHandlingMode("human");
        conversationMapper.updateById(conv);

        eventPublisher.publishToAgents(
                null,
                new RealtimeEvent("conversation.updated", RealtimeEventPayloads.toConversationPayload(conv))
        );
        return conv;
    }

    @Transactional
    public ConversationEntity markReadByAgent(Long conversationId) {
        ConversationEntity conv = lockConversation(conversationId);
        conv.setUnreadAgentCount(0);
        conversationMapper.updateById(conv);

        eventPublisher.publishToAgents(
                conv.getAssigneeAgentId(),
                new RealtimeEvent("conversation.updated", RealtimeEventPayloads.toConversationPayload(conv))
        );
        return conv;
    }

    @Transactional
    public ConversationEntity resolveConversation(Long conversationId) {
        ConversationEntity conv = lockConversation(conversationId);
        conv.setStatus("resolved");
        conv.setResolvedAt(LocalDateTime.now());
        conv.setUnreadAgentCount(0);
        conversationMapper.updateById(conv);

        eventPublisher.publishToAgents(
                null,
                new RealtimeEvent("conversation.updated", RealtimeEventPayloads.toConversationPayload(conv))
        );
        return conv;
    }

    private ConversationEntity lockConversation(Long conversationId) {
        ConversationEntity conv = conversationMapper.selectOne(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getId, conversationId)
                        .last("FOR UPDATE")
        );
        if (conv == null) {
            throw new WeftiqException(ErrorCode.CONVERSATION_NOT_FOUND, "会话不存在: " + conversationId);
        }
        return conv;
    }

    public record ConversationSummary(
            ConversationEntity conversation,
            VisitorEntity visitor,
            ChannelEntity channel
    ) {
    }
}
