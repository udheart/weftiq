package com.weftiq.server.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.agent.AgentService;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.spi.im.RealtimeEvent;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 坐席工作台 WebSocket 处理器（/ws/agent?agentId=xxx）。
 * 负责维护坐席在线连接并下发实时会话变更与新消息事件。
 */
@Component
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AgentWebSocketHandler extends TextWebSocketHandler {

    private static final String ATTR_AGENT_ID = "agentId";
    private static final String ATTR_SAFE_SESSION = "safeSession";

    private final AgentService agentService;
    private final WebSocketSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    public AgentWebSocketHandler(
            AgentService agentService,
            WebSocketSessionRegistry sessionRegistry,
            ObjectMapper objectMapper
    ) {
        this.agentService = agentService;
        this.sessionRegistry = sessionRegistry;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        MultiValueMap<String, String> params = session.getUri() != null
                ? UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams()
                : UriComponentsBuilder.newInstance().build().getQueryParams();

        String rawAgentId = params.getFirst("agentId");
        if (rawAgentId == null || rawAgentId.isBlank()) {
            sendErrorAndClose(session, ErrorCode.BAD_REQUEST.getCode(), "缺少必要的 agentId 参数");
            return;
        }

        Long agentId;
        try {
            agentId = Long.parseLong(rawAgentId.trim());
        } catch (NumberFormatException ex) {
            sendErrorAndClose(session, ErrorCode.BAD_REQUEST.getCode(), "非法的 agentId 参数");
            return;
        }

        AgentEntity agent;
        try {
            agent = agentService.getById(agentId);
        } catch (WeftiqException ex) {
            sendErrorAndClose(session, ex.getCode(), ex.getMessage());
            return;
        }

        if (!Boolean.TRUE.equals(agent.getEnabled())) {
            sendErrorAndClose(session, ErrorCode.BAD_REQUEST.getCode(), "坐席账号已被停用");
            return;
        }

        WebSocketSession safeSession = sessionRegistry.registerAgent(agent.getId(), session);
        session.getAttributes().put(ATTR_AGENT_ID, agent.getId());
        session.getAttributes().put(ATTR_SAFE_SESSION, safeSession);

        Map<String, Object> connectedData = new LinkedHashMap<>();
        connectedData.put("role", "agent");
        connectedData.put("agentId", String.valueOf(agent.getId()));
        connectedData.put("displayName", agent.getDisplayName());
        sessionRegistry.sendDirect(safeSession, new RealtimeEvent("connected", connectedData));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        WebSocketSession safeSession = getSafeSession(session);
        try {
            JsonNode root = objectMapper.readTree(message.getPayload());
            if ("ping".equals(root.path("type").asText(""))) {
                sessionRegistry.sendDirect(safeSession, new RealtimeEvent("pong", null));
            }
        } catch (Exception ex) {
            sessionRegistry.sendDirect(safeSession, new RealtimeEvent(
                    "error",
                    Map.of("code", ErrorCode.BAD_REQUEST.getCode(), "message", "消息帧解析失败")
            ));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        cleanup(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        cleanup(session);
    }

    private void cleanup(WebSocketSession session) {
        Long agentId = (Long) session.getAttributes().get(ATTR_AGENT_ID);
        sessionRegistry.unregisterAgent(agentId, session.getId());
    }

    private void sendErrorAndClose(WebSocketSession session, String code, String message) throws IOException {
        sessionRegistry.sendDirect(session, new RealtimeEvent("error", Map.of("code", code, "message", message)));
        session.close(CloseStatus.POLICY_VIOLATION);
    }

    private static WebSocketSession getSafeSession(WebSocketSession raw) {
        Object attr = raw.getAttributes().get(ATTR_SAFE_SESSION);
        return attr instanceof WebSocketSession s ? s : raw;
    }
}
