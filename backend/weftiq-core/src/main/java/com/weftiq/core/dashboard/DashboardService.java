package com.weftiq.core.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.AiInteractionEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.AiInteractionMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作台今日基础运营概览统计服务。
 */
public class DashboardService {

    private static final List<String> AI_EFFECTIVE_ADOPTIONS = List.of("adopted", "edited", "sent_auto");

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final AgentMapper agentMapper;
    private final ChannelMapper channelMapper;
    private final AiInteractionMapper aiInteractionMapper;

    public DashboardService(
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            AgentMapper agentMapper,
            ChannelMapper channelMapper,
            AiInteractionMapper aiInteractionMapper
    ) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.agentMapper = agentMapper;
        this.channelMapper = channelMapper;
        this.aiInteractionMapper = aiInteractionMapper;
    }

    public DashboardOverview getTodayOverview() {
        LocalDateTime startOfToday = LocalDate.now().atStartOfDay();

        long todayConversations = safeCount(conversationMapper.selectCount(
                new LambdaQueryWrapper<ConversationEntity>().ge(ConversationEntity::getCreatedAt, startOfToday)
        ));
        long todayResolved = safeCount(conversationMapper.selectCount(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getStatus, "resolved")
                        .ge(ConversationEntity::getResolvedAt, startOfToday)
        ));
        long openConversations = safeCount(conversationMapper.selectCount(
                new LambdaQueryWrapper<ConversationEntity>().eq(ConversationEntity::getStatus, "open")
        ));
        long queuedConversations = safeCount(conversationMapper.selectCount(
                new LambdaQueryWrapper<ConversationEntity>().eq(ConversationEntity::getStatus, "queued")
        ));
        long botConversations = safeCount(conversationMapper.selectCount(
                new LambdaQueryWrapper<ConversationEntity>().eq(ConversationEntity::getStatus, "bot")
        ));

        long onlineAgents = safeCount(agentMapper.selectCount(
                new LambdaQueryWrapper<AgentEntity>()
                        .eq(AgentEntity::getEnabled, true)
                        .eq(AgentEntity::getOnlineStatus, "online")
        ));
        long busyAgents = safeCount(agentMapper.selectCount(
                new LambdaQueryWrapper<AgentEntity>()
                        .eq(AgentEntity::getEnabled, true)
                        .eq(AgentEntity::getOnlineStatus, "busy")
        ));
        long totalAgents = safeCount(agentMapper.selectCount(
                new LambdaQueryWrapper<AgentEntity>().eq(AgentEntity::getEnabled, true)
        ));
        long enabledChannels = safeCount(channelMapper.selectCount(
                new LambdaQueryWrapper<ChannelEntity>().eq(ChannelEntity::getEnabled, true)
        ));

        long todayMessages = safeCount(messageMapper.selectCount(
                new LambdaQueryWrapper<MessageEntity>().ge(MessageEntity::getCreatedAt, startOfToday)
        ));
        long todayAiInteractions = safeCount(aiInteractionMapper.selectCount(
                new LambdaQueryWrapper<AiInteractionEntity>()
                        .ge(AiInteractionEntity::getCreatedAt, startOfToday)
                        .eq(AiInteractionEntity::getStatus, "success")
        ));
        long todayAiAdopted = safeCount(aiInteractionMapper.selectCount(
                new LambdaQueryWrapper<AiInteractionEntity>()
                        .ge(AiInteractionEntity::getCreatedAt, startOfToday)
                        .in(AiInteractionEntity::getAdoptionStatus, AI_EFFECTIVE_ADOPTIONS)
        ));

        return new DashboardOverview(
                todayConversations,
                todayResolved,
                openConversations,
                queuedConversations,
                botConversations,
                onlineAgents,
                busyAgents,
                totalAgents,
                enabledChannels,
                todayMessages,
                todayAiInteractions,
                todayAiAdopted
        );
    }

    private static long safeCount(Long value) {
        return value != null ? value : 0L;
    }

    public record DashboardOverview(
            long todayConversations,
            long todayResolved,
            long openConversations,
            long queuedConversations,
            long botConversations,
            long onlineAgents,
            long busyAgents,
            long totalAgents,
            long enabledChannels,
            long todayMessages,
            long todayAiInteractions,
            long todayAiAdopted
    ) {
    }
}
