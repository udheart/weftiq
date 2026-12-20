package com.weftiq.server.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.channel.ChannelService;
import com.weftiq.core.conversation.ConversationService;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.InboundMessageService;
import com.weftiq.core.messaging.InboundMessageService.InboundReceiveResult;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.message.FilePayload;
import com.weftiq.spi.message.ImagePayload;
import com.weftiq.spi.message.InboundMessage;
import com.weftiq.spi.message.MessagePayload;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.TextPayload;
import com.weftiq.spi.message.VisitorSnapshot;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 网站访客端 WebSocket 处理器（/ws/visitor?channelKey=xxx&visitorUid=xxx）。
 * 负责将访客端原生 JSON 帧转换为标准化 InboundMessage 并交由统一入站服务处理。
 */
@Component
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class VisitorWebSocketHandler extends TextWebSocketHandler {

    private static final String ATTR_CHANNEL_ID = "channelId";
    private static final String ATTR_CHANNEL_TYPE = "channelType";
    private static final String ATTR_VISITOR_UID = "visitorUid";
    private static final String ATTR_SAFE_SESSION = "safeSession";

    private final ChannelService channelService;
    private final InboundMessageService inboundMessageService;
    private final ConversationService conversationService;
    private final WebSocketSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    public VisitorWebSocketHandler(
            ChannelService channelService,
            InboundMessageService inboundMessageService,
            ConversationService conversationService,
            WebSocketSessionRegistry sessionRegistry,
            ObjectMapper objectMapper
    ) {
        this.channelService = channelService;
        this.inboundMessageService = inboundMessageService;
        this.conversationService = conversationService;
        this.sessionRegistry = sessionRegistry;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        MultiValueMap<String, String> params = parseQueryParams(session);
        String channelKey = firstParam(params, "channelKey");
        String visitorUid = firstParam(params, "visitorUid");

        if (isBlank(channelKey) || isBlank(visitorUid)) {
            sendErrorAndClose(session, ErrorCode.BAD_REQUEST.getCode(), "缺少必要的 channelKey 或 visitorUid 参数");
            return;
        }

        Optional<ChannelEntity> channelOpt = channelService.findByChannelKey(channelKey.trim());
        if (channelOpt.isEmpty()) {
            sendErrorAndClose(session, ErrorCode.CHANNEL_NOT_FOUND.getCode(), "渠道标识不存在: " + channelKey);
            return;
        }
        ChannelEntity channel = channelOpt.get();
        if (!Boolean.TRUE.equals(channel.getEnabled())) {
            sendErrorAndClose(session, ErrorCode.CHANNEL_DISABLED.getCode(), ErrorCode.CHANNEL_DISABLED.getDefaultMessage());
            return;
        }

        String trimmedUid = visitorUid.trim();
        WebSocketSession safeSession = sessionRegistry.registerVisitor(channel.getId(), trimmedUid, session);
        session.getAttributes().put(ATTR_CHANNEL_ID, channel.getId());
        session.getAttributes().put(ATTR_CHANNEL_TYPE, channel.getChannelType());
        session.getAttributes().put(ATTR_VISITOR_UID, trimmedUid);
        session.getAttributes().put(ATTR_SAFE_SESSION, safeSession);

        Map<String, Object> connectedData = new LinkedHashMap<>();
        connectedData.put("role", "visitor");
        connectedData.put("channelId", String.valueOf(channel.getId()));
        connectedData.put("channelKey", channel.getChannelKey());
        connectedData.put("visitorUid", trimmedUid);
        sessionRegistry.sendDirect(safeSession, new RealtimeEvent("connected", connectedData));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) {
        WebSocketSession safeSession = getSafeSession(session);
        try {
            JsonNode root = objectMapper.readTree(textMessage.getPayload());
            String type = root.path("type").asText("");
            if ("ping".equals(type)) {
                sessionRegistry.sendDirect(safeSession, new RealtimeEvent("pong", null));
                return;
            }
            if ("conversation.read".equals(type)) {
                Long channelId = (Long) session.getAttributes().get(ATTR_CHANNEL_ID);
                String visitorUid = (String) session.getAttributes().get(ATTR_VISITOR_UID);
                Long convId = parseLongId(textOrNull(root, "conversationId"));
                conversationService.markReadByVisitor(channelId, visitorUid, convId);
                return;
            }
            if ("typing".equals(type)) {
                Long channelId = (Long) session.getAttributes().get(ATTR_CHANNEL_ID);
                String visitorUid = (String) session.getAttributes().get(ATTR_VISITOR_UID);
                Long convId = parseLongId(textOrNull(root, "conversationId"));
                boolean typing = root.path("typing").asBoolean(true);
                conversationService.resolveAgentRoutingTarget(channelId, visitorUid, convId)
                        .ifPresent(target -> {
                            Map<String, Object> typingPayload = new LinkedHashMap<>();
                            typingPayload.put("conversationId", String.valueOf(target.conversationId()));
                            typingPayload.put("senderType", "visitor");
                            typingPayload.put("typing", typing);
                            sessionRegistry.publishToAgents(
                                    target.assigneeAgentId(),
                                    new RealtimeEvent("typing", typingPayload)
                            );
                        });
                return;
            }
            if (!"message.send".equals(type)) {
                sendError(safeSession, ErrorCode.BAD_REQUEST.getCode(), "不支持的消息帧类型: " + type);
                return;
            }

            String rawMsgType = root.path("msgType").asText("text").trim().toLowerCase();
            String rawContent = textOrNull(root, "content");
            JsonNode payloadNode = root.path("payload");

            MessageType msgType;
            MessagePayload payload;
            String content;
            switch (rawMsgType) {
                case "image" -> {
                    String url = textOrNull(payloadNode, "url");
                    if (isBlank(url)) {
                        sendError(safeSession, ErrorCode.VALIDATION_ERROR.getCode(), "图片消息缺少有效的 url");
                        return;
                    }
                    msgType = MessageType.IMAGE;
                    payload = new ImagePayload(
                            url,
                            null,
                            null,
                            longOrNull(payloadNode, "sizeBytes"),
                            textOrNull(payloadNode, "mimeType")
                    );
                    content = rawContent != null ? rawContent : "[图片]";
                }
                case "file" -> {
                    String url = textOrNull(payloadNode, "url");
                    if (isBlank(url)) {
                        sendError(safeSession, ErrorCode.VALIDATION_ERROR.getCode(), "文件消息缺少有效的 url");
                        return;
                    }
                    String fileName = textOrNull(payloadNode, "fileName");
                    msgType = MessageType.FILE;
                    payload = new FilePayload(
                            url,
                            fileName != null ? fileName : "附件",
                            longOrNull(payloadNode, "sizeBytes"),
                            textOrNull(payloadNode, "mimeType")
                    );
                    content = rawContent != null ? rawContent : (fileName != null ? fileName : "[文件]");
                }
                case "text" -> {
                    if (isBlank(rawContent)) {
                        sendError(safeSession, ErrorCode.VALIDATION_ERROR.getCode(), "消息内容不能为空");
                        return;
                    }
                    msgType = MessageType.TEXT;
                    payload = new TextPayload(rawContent);
                    content = rawContent;
                }
                default -> {
                    sendError(safeSession, ErrorCode.BAD_REQUEST.getCode(), "不支持的消息类型: " + rawMsgType);
                    return;
                }
            }

            Long channelId = (Long) session.getAttributes().get(ATTR_CHANNEL_ID);
            String channelType = (String) session.getAttributes().get(ATTR_CHANNEL_TYPE);
            String visitorUid = (String) session.getAttributes().get(ATTR_VISITOR_UID);
            String clientMsgId = textOrNull(root, "clientMsgId");
            String displayName = textOrNull(root, "displayName");

            VisitorSnapshot snapshot = displayName != null
                    ? new VisitorSnapshot(displayName, null, null, null, null)
                    : null;

            InboundMessage inbound = new InboundMessage(
                    channelId,
                    channelType,
                    visitorUid,
                    null,
                    null,
                    clientMsgId,
                    msgType,
                    content,
                    payload,
                    null,
                    snapshot,
                    null,
                    Instant.now()
            );

            InboundReceiveResult result = inboundMessageService.receive(inbound);
            Map<String, Object> ack = new LinkedHashMap<>();
            ack.put("clientMsgId", clientMsgId);
            ack.put("conversationId", String.valueOf(result.conversation().getId()));
            ack.put("messageId", String.valueOf(result.message().getId()));
            ack.put("seq", result.message().getSeq());
            ack.put("deduplicated", result.deduplicated());
            ack.put("createdAt", result.message().getCreatedAt());
            sessionRegistry.sendDirect(safeSession, new RealtimeEvent("message.ack", ack));
        } catch (WeftiqException ex) {
            sendError(safeSession, ex.getCode(), ex.getMessage());
        } catch (Exception ex) {
            sendError(safeSession, ErrorCode.BAD_REQUEST.getCode(), "消息帧解析失败");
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
        Long channelId = (Long) session.getAttributes().get(ATTR_CHANNEL_ID);
        String visitorUid = (String) session.getAttributes().get(ATTR_VISITOR_UID);
        sessionRegistry.unregisterVisitor(channelId, visitorUid, session.getId());
    }

    private void sendError(WebSocketSession session, String code, String message) {
        sessionRegistry.sendDirect(session, new RealtimeEvent("error", Map.of("code", code, "message", message)));
    }

    private void sendErrorAndClose(WebSocketSession session, String code, String message) throws IOException {
        sendError(session, code, message);
        session.close(CloseStatus.POLICY_VIOLATION);
    }

    private static WebSocketSession getSafeSession(WebSocketSession raw) {
        Object attr = raw.getAttributes().get(ATTR_SAFE_SESSION);
        return attr instanceof WebSocketSession s ? s : raw;
    }

    private static MultiValueMap<String, String> parseQueryParams(WebSocketSession session) {
        if (session.getUri() == null) {
            return UriComponentsBuilder.newInstance().build().getQueryParams();
        }
        return UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
    }

    private static String firstParam(MultiValueMap<String, String> params, String key) {
        return params.getFirst(key);
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return null;
        }
        String text = child.asText();
        return isBlank(text) ? null : text.trim();
    }

    private static Long longOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asLong();
    }

    private static Long parseLongId(String raw) {
        if (isBlank(raw)) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
