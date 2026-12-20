package com.weftiq.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.channel.ChannelService;
import com.weftiq.core.channel.WebhookSignatureSupport;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.InboundMessageService;
import com.weftiq.core.messaging.InboundMessageService.InboundReceiveResult;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.spi.message.FilePayload;
import com.weftiq.spi.message.ImagePayload;
import com.weftiq.spi.message.InboundMessage;
import com.weftiq.spi.message.MessagePayload;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.ReplyWindowPolicy;
import com.weftiq.spi.message.TextPayload;
import com.weftiq.spi.message.VisitorSnapshot;
import java.time.Instant;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放自定义 Webhook 渠道入站接收控制器。
 * 支持 HMAC-SHA256 签名校验（X-Weftiq-Signature: sha256=...），将外部系统事件转换为标准化 InboundMessage。
 */
@RestController
@RequestMapping("/api/v1/webhooks")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WebhookController {

    private final ChannelService channelService;
    private final InboundMessageService inboundMessageService;
    private final ObjectMapper objectMapper;

    public WebhookController(
            ChannelService channelService,
            InboundMessageService inboundMessageService,
            ObjectMapper objectMapper
    ) {
        this.channelService = channelService;
        this.inboundMessageService = inboundMessageService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/{channelKey}/inbound")
    public WebhookInboundAck receiveInbound(
            @PathVariable("channelKey") String channelKey,
            @RequestHeader(value = WebhookSignatureSupport.SIGNATURE_HEADER, required = false) String signature,
            @RequestBody byte[] rawBody
    ) {
        ChannelEntity channel = channelService.findByChannelKey(channelKey.trim())
                .orElseThrow(() -> new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND, "渠道标识不存在: " + channelKey));
        if (!"webhook".equals(channel.getChannelType())) {
            throw new WeftiqException(ErrorCode.BAD_REQUEST, "目标渠道不是 webhook 类型");
        }
        if (!Boolean.TRUE.equals(channel.getEnabled())) {
            throw new WeftiqException(ErrorCode.CHANNEL_DISABLED);
        }

        String secret = readConfigString(channel.getConfig(), "webhookSecret");
        if (secret != null && !WebhookSignatureSupport.verify(secret, rawBody, signature)) {
            throw new WeftiqException(ErrorCode.WEBHOOK_SIGNATURE_INVALID);
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new WeftiqException(ErrorCode.BAD_REQUEST, "Webhook 请求体 JSON 格式不正确");
        }

        String externalUserId = textOrNull(root, "externalUserId");
        if (externalUserId == null) {
            throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "externalUserId 不能为空");
        }

        String externalMsgId = textOrNull(root, "externalMsgId");
        String externalConversationId = textOrNull(root, "externalConversationId");
        String rawMsgType = root.path("msgType").asText("text").trim().toLowerCase();
        String rawContent = textOrNull(root, "content");
        JsonNode payloadNode = root.path("payload");

        MessageType msgType;
        MessagePayload payload;
        String content;
        switch (rawMsgType) {
            case "image" -> {
                String url = textOrNull(payloadNode, "url");
                if (url == null) {
                    throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "图片消息必须提供 payload.url");
                }
                msgType = MessageType.IMAGE;
                payload = new ImagePayload(
                        url,
                        intOrNull(payloadNode, "width"),
                        intOrNull(payloadNode, "height"),
                        longOrNull(payloadNode, "sizeBytes"),
                        textOrNull(payloadNode, "mimeType")
                );
                content = rawContent != null ? rawContent : "[图片]";
            }
            case "file" -> {
                String url = textOrNull(payloadNode, "url");
                if (url == null) {
                    throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "文件消息必须提供 payload.url");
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
                if (rawContent == null) {
                    throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "文本消息 content 不能为空");
                }
                msgType = MessageType.TEXT;
                payload = new TextPayload(rawContent);
                content = rawContent;
            }
            default -> throw new WeftiqException(ErrorCode.BAD_REQUEST, "不支持的 Webhook 消息类型: " + rawMsgType);
        }

        VisitorSnapshot visitor = parseVisitor(root.path("visitor"));
        ReplyWindowPolicy replyWindow = parseReplyWindow(root);

        InboundMessage inbound = new InboundMessage(
                channel.getId(),
                channel.getChannelType(),
                externalUserId,
                externalConversationId,
                externalMsgId,
                null,
                msgType,
                content,
                payload,
                replyWindow,
                visitor,
                null,
                Instant.now()
        );

        InboundReceiveResult result = inboundMessageService.receive(inbound);
        return new WebhookInboundAck(
                String.valueOf(result.conversation().getId()),
                String.valueOf(result.message().getId()),
                result.message().getSeq(),
                result.deduplicated()
        );
    }

    private static VisitorSnapshot parseVisitor(JsonNode node) {
        if (node == null || !node.isObject()) {
            return null;
        }
        String displayName = textOrNull(node, "displayName");
        String avatarUrl = textOrNull(node, "avatarUrl");
        String phone = textOrNull(node, "phone");
        String email = textOrNull(node, "email");
        if (displayName == null && avatarUrl == null && phone == null && email == null) {
            return null;
        }
        return new VisitorSnapshot(displayName, avatarUrl, phone, email, null);
    }

    private static ReplyWindowPolicy parseReplyWindow(JsonNode root) {
        String deadlineStr = textOrNull(root, "replyDeadlineAt");
        Integer quota = intOrNull(root, "replyQuotaRemaining");
        if (deadlineStr == null && quota == null) {
            return null;
        }
        Instant deadline = null;
        if (deadlineStr != null) {
            try {
                deadline = Instant.parse(deadlineStr);
            } catch (Exception ex) {
                throw new WeftiqException(ErrorCode.BAD_REQUEST, "replyDeadlineAt 必须为 ISO-8601 时间格式");
            }
        }
        return new ReplyWindowPolicy(deadline, quota);
    }

    private static String readConfigString(Map<String, Object> cfg, String key) {
        if (cfg == null) {
            return null;
        }
        Object raw = cfg.get(key);
        return raw instanceof String s && !s.isBlank() ? s.trim() : null;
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
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static Integer intOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asInt();
    }

    private static Long longOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asLong();
    }

    public record WebhookInboundAck(
            String conversationId,
            String messageId,
            Long seq,
            boolean deduplicated
    ) {
    }
}
