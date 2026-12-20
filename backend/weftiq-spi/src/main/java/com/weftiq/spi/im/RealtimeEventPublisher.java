package com.weftiq.spi.im;

/**
 * 实时消息推送扩展点。
 * 社区版单机由本地 WebSocket 会话注册表实现；企业版多节点集群可替换为 Redis Pub/Sub 或 Netty 总线。
 */
public interface RealtimeEventPublisher {

    /**
     * 推送事件给目标坐席；当 assigneeAgentId 为空（如排队池会话）时广播给全部在线坐席。
     */
    void publishToAgents(Long assigneeAgentId, RealtimeEvent event);

    /**
     * 推送事件给指定渠道下的访客端连接。
     */
    void publishToVisitor(Long channelId, String externalUserId, RealtimeEvent event);
}
