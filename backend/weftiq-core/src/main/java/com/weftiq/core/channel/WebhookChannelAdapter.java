package com.weftiq.core.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.OutboundMessage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 社区版内置开放 Webhook 渠道出站适配器。
 * 将坐席或 AI 回复序列化为标准 JSON，附带 HMAC-SHA256 签名推送至渠道配置的 callbackUrl。
 */
public class WebhookChannelAdapter implements ChannelAdapter {

    private final ChannelMapper channelMapper;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public WebhookChannelAdapter(ChannelMapper channelMapper, ObjectMapper objectMapper) {
        this.channelMapper = channelMapper;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public String getChannelType() {
        return "webhook";
    }

    @Override
    public String getDisplayName() {
        return "Open Webhook";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public DeliveryResult send(OutboundMessage message) {
        ChannelEntity channel = channelMapper.selectById(message.channelId());
        if (channel == null) {
            return DeliveryResult.failed("CHANNEL_NOT_FOUND", "渠道配置不存在", false);
        }
        Map<String, Object> cfg = channel.getConfig();
        String callbackUrl = readConfigString(cfg, "callbackUrl");
        if (callbackUrl == null) {
            return DeliveryResult.failed("WEBHOOK_NO_CALLBACK_URL", "当前 Webhook 渠道未配置出站回调地址 callbackUrl", false);
        }
        String secret = readConfigString(cfg, "webhookSecret");

        Map<String, Object> bodyMap = new LinkedHashMap<>();
        bodyMap.put("event", "message.outbound");
        bodyMap.put("messageId", String.valueOf(message.messageId()));
        bodyMap.put("conversationId", String.valueOf(message.conversationId()));
        bodyMap.put("channelId", String.valueOf(message.channelId()));
        bodyMap.put("channelKey", channel.getChannelKey());
        bodyMap.put("externalUserId", message.externalUserId());
        bodyMap.put("externalConversationId", message.externalConversationId());
        bodyMap.put("senderType", message.senderType().name().toLowerCase());
        bodyMap.put("msgType", message.msgType().name().toLowerCase());
        bodyMap.put("content", message.content());
        bodyMap.put("payload", message.payload());

        try {
            byte[] bodyBytes = objectMapper.writeValueAsBytes(bodyMap);
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(URI.create(callbackUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(bodyBytes));
            if (secret != null) {
                reqBuilder.header(WebhookSignatureSupport.SIGNATURE_HEADER, WebhookSignatureSupport.sign(secret, bodyBytes));
            }

            HttpResponse<String> response = httpClient.send(
                    reqBuilder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                String externalMsgId = extractExternalMsgId(response.body());
                return DeliveryResult.ok(externalMsgId);
            }
            boolean retryable = status >= 500 || status == 429;
            return DeliveryResult.failed("WEBHOOK_HTTP_" + status, "Webhook 回调返回状态 " + status, retryable);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return DeliveryResult.failed("WEBHOOK_INTERRUPTED", "Webhook 回调被中断", true);
        } catch (IllegalArgumentException ex) {
            return DeliveryResult.failed("WEBHOOK_INVALID_URL", "Webhook 回调地址不合法: " + callbackUrl, false);
        } catch (IOException ex) {
            return DeliveryResult.failed("WEBHOOK_IO_ERROR", "Webhook 回调连接失败: " + ex.getMessage(), true);
        }
    }

    private String extractExternalMsgId(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            String extId = root.path("externalMsgId").asText("");
            return extId.isBlank() ? null : extId.trim();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String readConfigString(Map<String, Object> cfg, String key) {
        if (cfg == null) {
            return null;
        }
        Object raw = cfg.get(key);
        if (raw instanceof String s && !s.isBlank()) {
            return s.trim();
        }
        return null;
    }
}
