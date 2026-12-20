package com.weftiq.server.ws;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 原生 WebSocket 路由注册配置。
 */
@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WeftiqWebSocketConfig implements WebSocketConfigurer {

    private final VisitorWebSocketHandler visitorWebSocketHandler;
    private final AgentWebSocketHandler agentWebSocketHandler;

    public WeftiqWebSocketConfig(
            VisitorWebSocketHandler visitorWebSocketHandler,
            AgentWebSocketHandler agentWebSocketHandler
    ) {
        this.visitorWebSocketHandler = visitorWebSocketHandler;
        this.agentWebSocketHandler = agentWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(visitorWebSocketHandler, "/ws/visitor")
                .setAllowedOriginPatterns("*");
        registry.addHandler(agentWebSocketHandler, "/ws/agent")
                .setAllowedOriginPatterns("*");
    }
}
