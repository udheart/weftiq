package com.weftiq.server.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

/**
 * 单机内存 WebSocket 在线会话注册表，同时作为社区版默认的实时事件推送实现。
 */
@Component
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WebSocketSessionRegistry implements RealtimeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSessionRegistry.class);
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int BUFFER_SIZE_LIMIT_BYTES = 64 * 1024;

    private final ObjectMapper objectMapper;
    private final Map<Long, Map<String, WebSocketSession>> agentSessions = new ConcurrentHashMap<>();
    private final Map<String, Map<String, WebSocketSession>> visitorSessions = new ConcurrentHashMap<>();

    public WebSocketSessionRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public WebSocketSession registerAgent(Long agentId, WebSocketSession rawSession) {
        WebSocketSession safeSession = wrap(rawSession);
        agentSessions.computeIfAbsent(agentId, key -> new ConcurrentHashMap<>())
                .put(safeSession.getId(), safeSession);
        return safeSession;
    }

    public void unregisterAgent(Long agentId, String sessionId) {
        if (agentId == null || sessionId == null) {
            return;
        }
        agentSessions.computeIfPresent(agentId, (key, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }

    /**
     * 主动断开指定坐席的全部实时连接（退出登录或账号停用时调用）。
     */
    public void closeAgentSessions(Long agentId) {
        if (agentId == null) {
            return;
        }
        Map<String, WebSocketSession> sessions = agentSessions.remove(agentId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        sessions.values().forEach(session -> {
            if (session.isOpen()) {
                try {
                    session.close(CloseStatus.NORMAL);
                } catch (IOException ex) {
                    log.debug("关闭坐席连接异常，sessionId={}", session.getId(), ex);
                }
            }
        });
    }

    public WebSocketSession registerVisitor(Long channelId, String externalUid, WebSocketSession rawSession) {
        WebSocketSession safeSession = wrap(rawSession);
        String visitorKey = buildVisitorKey(channelId, externalUid);
        visitorSessions.computeIfAbsent(visitorKey, key -> new ConcurrentHashMap<>())
                .put(safeSession.getId(), safeSession);
        return safeSession;
    }

    public void unregisterVisitor(Long channelId, String externalUid, String sessionId) {
        if (channelId == null || externalUid == null || sessionId == null) {
            return;
        }
        String visitorKey = buildVisitorKey(channelId, externalUid);
        visitorSessions.computeIfPresent(visitorKey, (key, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }

    public void sendDirect(WebSocketSession session, RealtimeEvent event) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(event);
            session.sendMessage(new TextMessage(json));
        } catch (IOException ex) {
            log.warn("WebSocket 定向推送失败，sessionId={}", session.getId(), ex);
        }
    }

    @Override
    public void publishToAgents(Long assigneeAgentId, RealtimeEvent event) {
        String json = serializeEvent(event);
        if (json == null) {
            return;
        }
        if (assigneeAgentId != null) {
            Map<String, WebSocketSession> sessions = agentSessions.get(assigneeAgentId);
            sendToSessionMap(sessions, json, () -> agentSessions.remove(assigneeAgentId));
            return;
        }
        agentSessions.forEach((agentId, sessions) ->
                sendToSessionMap(sessions, json, () -> agentSessions.remove(agentId)));
    }

    @Override
    public void publishToVisitor(Long channelId, String externalUserId, RealtimeEvent event) {
        if (channelId == null || externalUserId == null || externalUserId.isBlank()) {
            return;
        }
        String json = serializeEvent(event);
        if (json == null) {
            return;
        }
        String visitorKey = buildVisitorKey(channelId, externalUserId);
        Map<String, WebSocketSession> sessions = visitorSessions.get(visitorKey);
        sendToSessionMap(sessions, json, () -> visitorSessions.remove(visitorKey));
    }

    private void sendToSessionMap(Map<String, WebSocketSession> sessions, String json, Runnable onEmpty) {
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        TextMessage frame = new TextMessage(json);
        sessions.forEach((sessionId, session) -> {
            if (!session.isOpen()) {
                sessions.remove(sessionId);
                return;
            }
            try {
                session.sendMessage(frame);
            } catch (Exception ex) {
                log.warn("WebSocket 广播推送失败，将移除异常连接 sessionId={}", sessionId, ex);
                sessions.remove(sessionId);
            }
        });
        if (sessions.isEmpty()) {
            onEmpty.run();
        }
    }

    private String serializeEvent(RealtimeEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (IOException ex) {
            log.error("序列化实时事件失败，type={}", event.type(), ex);
            return null;
        }
    }

    private static WebSocketSession wrap(WebSocketSession session) {
        if (session instanceof ConcurrentWebSocketSessionDecorator) {
            return session;
        }
        return new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT_BYTES);
    }

    private static String buildVisitorKey(Long channelId, String externalUid) {
        return channelId + ":" + externalUid;
    }
}
