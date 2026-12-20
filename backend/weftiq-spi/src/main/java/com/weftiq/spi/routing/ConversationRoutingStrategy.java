package com.weftiq.spi.routing;

import java.util.Optional;

/**
 * 会话路由分配策略扩展点。
 * 社区版默认按在线坐席负载最少分配；企业版可覆盖为技能组、VIP 或熟客优先路由。
 */
public interface ConversationRoutingStrategy {

    /**
     * 为新进入的会话选择接待坐席；返回空表示当前无可用坐席，会话进入排队池。
     */
    Optional<Long> assignAgent(Long channelId, Long visitorId);
}
