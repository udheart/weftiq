package com.weftiq.core.routing;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.spi.routing.ConversationRoutingStrategy;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 社区版默认会话路由策略：从启用且在线的坐席中选取未满载、当前接待量最少的坐席。
 */
public class LeastLoadedRoutingStrategy implements ConversationRoutingStrategy {

    private final AgentMapper agentMapper;
    private final ConversationMapper conversationMapper;

    public LeastLoadedRoutingStrategy(AgentMapper agentMapper, ConversationMapper conversationMapper) {
        this.agentMapper = agentMapper;
        this.conversationMapper = conversationMapper;
    }

    @Override
    public Optional<Long> assignAgent(Long channelId, Long visitorId) {
        List<AgentEntity> onlineAgents = agentMapper.selectList(
                new LambdaQueryWrapper<AgentEntity>()
                        .eq(AgentEntity::getEnabled, true)
                        .eq(AgentEntity::getOnlineStatus, "online")
        );
        if (onlineAgents.isEmpty()) {
            return Optional.empty();
        }

        List<Long> agentIds = onlineAgents.stream().map(AgentEntity::getId).toList();
        List<ConversationEntity> openConversations = conversationMapper.selectList(
                new LambdaQueryWrapper<ConversationEntity>()
                        .in(ConversationEntity::getAssigneeAgentId, agentIds)
                        .eq(ConversationEntity::getStatus, "open")
        );

        Map<Long, Long> loadMap = new HashMap<>();
        for (ConversationEntity conv : openConversations) {
            loadMap.merge(conv.getAssigneeAgentId(), 1L, Long::sum);
        }

        return onlineAgents.stream()
                .filter(agent -> {
                    long currentLoad = loadMap.getOrDefault(agent.getId(), 0L);
                    int maxChats = agent.getMaxConcurrentChats() != null ? agent.getMaxConcurrentChats() : 10;
                    return currentLoad < maxChats;
                })
                .min(Comparator
                        .comparingLong((AgentEntity a) -> loadMap.getOrDefault(a.getId(), 0L))
                        .thenComparing(AgentEntity::getId))
                .map(AgentEntity::getId);
    }
}
