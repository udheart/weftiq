package com.weftiq.server.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.weftiq.core.channel.WebhookChannelAdapter;
import com.weftiq.core.channel.WebhookSignatureSupport;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.storage.LocalMediaStorageProvider;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.OutboundMessage;
import com.weftiq.spi.message.SenderType;
import com.weftiq.spi.message.TextPayload;
import com.weftiq.spi.storage.LoadedMedia;
import com.weftiq.spi.storage.StoredMedia;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 本地媒体存储安全校验与开放 Webhook 双向签名推送单元测试。
 */
class MediaAndWebhookTests {

    @TempDir
    Path tempDir;

    @Test
    void localStorageStoresAllowedFilesAndRejectsUnsafeExtensionsAndTraversal() throws Exception {
        LocalMediaStorageProvider storage = new LocalMediaStorageProvider(tempDir.toString(), 1);
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A};

        StoredMedia stored = storage.store("screenshot.png", "image/png", new ByteArrayInputStream(pngBytes), pngBytes.length);
        assertThat(stored.image()).isTrue();
        assertThat(stored.url()).startsWith("/api/v1/media/");
        assertThat(stored.sizeBytes()).isEqualTo(pngBytes.length);

        Optional<LoadedMedia> loaded = storage.load(stored.objectKey());
        assertThat(loaded).isPresent();
        try (var in = loaded.get().inputStream()) {
            assertThat(in.readAllBytes()).isEqualTo(pngBytes);
        }

        // 拒绝危险后缀与路径穿越
        assertThatThrownBy(() -> storage.store("evil.html", "text/html", new ByteArrayInputStream("<h1>x</h1>".getBytes()), 10))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getCode()).isEqualTo(ErrorCode.MEDIA_INVALID_TYPE.getCode()));

        assertThat(storage.load("../../etc/passwd")).isEmpty();
    }

    @Test
    void webhookAdapterSignsAndDeliversOutboundPayload() throws Exception {
        AtomicReference<String> receivedSig = new AtomicReference<>();
        AtomicReference<byte[]> receivedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/callback", exchange -> {
            receivedSig.set(exchange.getRequestHeaders().getFirst(WebhookSignatureSupport.SIGNATURE_HEADER));
            receivedBody.set(exchange.getRequestBody().readAllBytes());
            byte[] resp = "{\"externalMsgId\":\"wh-ack-888\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(resp);
            }
        });
        server.start();

        try {
            int port = server.getAddress().getPort();
            ChannelMapper channelMapper = mock(ChannelMapper.class);
            ChannelEntity channel = new ChannelEntity();
            channel.setId(50L);
            channel.setChannelType("webhook");
            channel.setChannelKey("crm_hook");
            channel.setConfig(Map.of(
                    "callbackUrl", "http://127.0.0.1:" + port + "/callback",
                    "webhookSecret", "wh-secret-2026"
            ));
            when(channelMapper.selectById(50L)).thenReturn(channel);

            WebhookChannelAdapter adapter = new WebhookChannelAdapter(channelMapper, new ObjectMapper());
            DeliveryResult result = adapter.send(new OutboundMessage(
                    100L, 200L, 50L, "webhook", "ext-user-1", "ext-conv-1",
                    SenderType.AGENT, 9L, MessageType.TEXT, "您好，已受理", new TextPayload("您好，已受理"), Map.of()
            ));

            assertThat(result.success()).isTrue();
            assertThat(result.externalMsgId()).isEqualTo("wh-ack-888");
            assertThat(WebhookSignatureSupport.verify("wh-secret-2026", receivedBody.get(), receivedSig.get())).isTrue();
            assertThat(new String(receivedBody.get(), StandardCharsets.UTF_8)).contains("您好，已受理");
        } finally {
            server.stop(0);
        }
    }
}
