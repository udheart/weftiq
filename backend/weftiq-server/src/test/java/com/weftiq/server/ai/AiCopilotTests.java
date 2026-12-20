package com.weftiq.server.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.weftiq.core.ai.AiAssistantService;
import com.weftiq.core.ai.OpenAiCompatibleCopilotProvider;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.messaging.OutboundMessageService;
import com.weftiq.core.messaging.OutboundMessageService.SendAiMessageCommand;
import com.weftiq.core.persistence.entity.AiInteractionEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.mapper.AiInteractionMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ai.AiChatMessage;
import com.weftiq.spi.ai.AiGenerateRequest;
import com.weftiq.spi.ai.AiGenerateResult;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.routing.ConversationRoutingStrategy;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * OpenAI 兼容流式推理、Copilot 推荐落库及自动接待转人工单元测试。
 */
class AiCopilotTests {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void propertiesEmbeddingFallsBackToMainConfig() {
        WeftiqProperties.Ai ai = new WeftiqProperties.Ai();
        ai.setBaseUrl("https://api.deepseek.com/v1");
        ai.setApiKey("sk-main");
        ai.setChatModel("deepseek-chat");
        ai.setEmbeddingBaseUrl("");
        ai.setEmbeddingApiKey("");
        ai.setEmbeddingModel("text-embedding-v3");

        assertThat(ai.resolveEmbeddingBaseUrl()).isEqualTo("https://api.deepseek.com/v1");
        assertThat(ai.resolveEmbeddingApiKey()).isEqualTo("sk-main");

        ai.setEmbeddingBaseUrl("https://api.siliconflow.cn/v1");
        ai.setEmbeddingApiKey("sk-embed");
        assertThat(ai.resolveEmbeddingBaseUrl()).isEqualTo("https://api.siliconflow.cn/v1");
        assertThat(ai.resolveEmbeddingApiKey()).isEqualTo("sk-embed");
    }

    @Test
    void openAiProviderParsesBlockingAndStreamingSseResponses() throws Exception {
        AtomicReference<String> receivedAuth = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            receivedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean isStream = reqBody.contains("\"stream\":true");

            if (isStream) {
                exchange.getResponseHeaders().add("Content-Type", "text/event-stream; charset=utf-8");
                String ssePayload = ""
                        + "data: {\"model\":\"mock-chat\",\"choices\":[{\"delta\":{\"content\":\"您好，\"}}]}\n\n"
                        + "data: {\"model\":\"mock-chat\",\"choices\":[{\"delta\":{\"content\":\"已为您核实\"}}]}\n\n"
                        + "data: {\"model\":\"mock-chat\",\"choices\":[{\"delta\":{\"content\":\"订单状态。\"}}],\"usage\":{\"prompt_tokens\":18,\"completion_tokens\":9}}\n\n"
                        + "data: [DONE]\n\n";
                byte[] bytes = ssePayload.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            } else {
                exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
                String json = "{\"model\":\"mock-chat\",\"choices\":[{\"message\":{\"content\":\"请提供订单号，我马上帮您查询。\"}}],\"usage\":{\"prompt_tokens\":20,\"completion_tokens\":12}}";
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            }
        });
        server.start();

        try {
            int port = server.getAddress().getPort();
            WeftiqProperties.Ai aiConfig = new WeftiqProperties.Ai();
            aiConfig.setEnabled(true);
            aiConfig.setBaseUrl("http://127.0.0.1:" + port + "/v1/");
            aiConfig.setApiKey("sk-test-token");
            aiConfig.setChatModel("mock-chat");
            aiConfig.setTimeoutSeconds(10);

            OpenAiCompatibleCopilotProvider provider = new OpenAiCompatibleCopilotProvider(aiConfig, objectMapper);
            AiGenerateRequest req = new AiGenerateRequest(
                    1L, "copilot_suggest", "你是客服助手",
                    List.of(new AiChatMessage("user", "我的订单到哪了？")), "请回复"
            );

            AiGenerateResult syncResult = provider.generate(req);
            assertThat(receivedAuth.get()).isEqualTo("Bearer sk-test-token");
            assertThat(syncResult.content()).isEqualTo("请提供订单号，我马上帮您查询。");
            assertThat(syncResult.promptTokens()).isEqualTo(20);
            assertThat(syncResult.completionTokens()).isEqualTo(12);

            List<String> deltas = new ArrayList<>();
            AiGenerateResult streamResult = provider.generateStream(req, deltas::add);
            assertThat(deltas).containsExactly("您好，", "已为您核实", "订单状态。");
            assertThat(streamResult.content()).isEqualTo("您好，已为您核实订单状态。");
            assertThat(streamResult.promptTokens()).isEqualTo(18);
            assertThat(streamResult.completionTokens()).isEqualTo(9);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void copilotSuggestStreamsAndPersistsAdoption() {
        ConversationMapper convMapper = mock(ConversationMapper.class);
        MessageMapper msgMapper = mock(MessageMapper.class);
        ChannelMapper channelMapper = mock(ChannelMapper.class);
        AiInteractionMapper interactionMapper = mock(AiInteractionMapper.class);
        ConversationRoutingStrategy routing = mock(ConversationRoutingStrategy.class);
        OutboundMessageService outbound = mock(OutboundMessageService.class);
        RealtimeEventPublisher publisher = mock(RealtimeEventPublisher.class);

        ConversationEntity conv = new ConversationEntity();
        conv.setId(300L);
        conv.setChannelId(10L);
        conv.setStatus("open");
        when(convMapper.selectById(300L)).thenReturn(conv);

        MessageEntity visitorMsg = new MessageEntity();
        visitorMsg.setId(401L);
        visitorMsg.setConversationId(300L);
        visitorMsg.setSeq(1L);
        visitorMsg.setSenderType("visitor");
        visitorMsg.setContent("支持开电子发票吗？");
        when(msgMapper.selectList(any())).thenReturn(List.of(visitorMsg));

        when(interactionMapper.insert(any(AiInteractionEntity.class))).thenAnswer(inv -> {
            AiInteractionEntity e = inv.getArgument(0);
            e.setId(9001L);
            return 1;
        });

        AiCopilotProvider fakeProvider = new AiCopilotProvider() {
            @Override
            public String getProviderId() {
                return "mock";
            }

            @Override
            public String getDisplayName() {
                return "Mock";
            }

            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public AiGenerateResult generate(AiGenerateRequest request) {
                return new AiGenerateResult("支持开具电子发票。", "mock-1", 10, 8, 120, List.of());
            }

            @Override
            public AiGenerateResult generateStream(AiGenerateRequest request, java.util.function.Consumer<String> deltaConsumer) {
                deltaConsumer.accept("支持开具");
                deltaConsumer.accept("电子发票。");
                return new AiGenerateResult("支持开具电子发票。", "mock-1", 10, 8, 120, List.of());
            }
        };

        AiAssistantService service = new AiAssistantService(
                List.of(fakeProvider), new WeftiqProperties(), convMapper, msgMapper, channelMapper,
                interactionMapper, routing, outbound, publisher, directTxTemplate()
        );
        try {
            List<String> chunks = new ArrayList<>();
            AiInteractionEntity interaction = service.streamCopilotSuggest(300L, 88L, chunks::add);

            assertThat(chunks).containsExactly("支持开具", "电子发票。");
            assertThat(interaction.getId()).isEqualTo(9001L);
            assertThat(interaction.getMode()).isEqualTo("copilot_suggest");
            assertThat(interaction.getAdoptionStatus()).isEqualTo("pending");
            assertThat(interaction.getOutputText()).isEqualTo("支持开具电子发票。");

            when(interactionMapper.selectById(9001L)).thenReturn(interaction);
            AiInteractionEntity adopted = service.updateAdoption(9001L, "adopted", 777L);
            assertThat(adopted.getAdoptionStatus()).isEqualTo("adopted");
            assertThat(adopted.getReplyMessageId()).isEqualTo(777L);
        } finally {
            service.destroy();
        }
    }

    @Test
    void autoReplyHandoffsOnKeywordWithoutCallingProvider() {
        ConversationMapper convMapper = mock(ConversationMapper.class);
        MessageMapper msgMapper = mock(MessageMapper.class);
        ChannelMapper channelMapper = mock(ChannelMapper.class);
        AiInteractionMapper interactionMapper = mock(AiInteractionMapper.class);
        ConversationRoutingStrategy routing = mock(ConversationRoutingStrategy.class);
        OutboundMessageService outbound = mock(OutboundMessageService.class);
        RealtimeEventPublisher publisher = mock(RealtimeEventPublisher.class);
        AiCopilotProvider provider = mock(AiCopilotProvider.class);

        when(provider.isEnabled()).thenReturn(true);
        when(provider.getProviderId()).thenReturn("mock");

        ConversationEntity conv = new ConversationEntity();
        conv.setId(500L);
        conv.setChannelId(10L);
        conv.setVisitorId(20L);
        conv.setStatus("bot");
        conv.setHandlingMode("ai");

        ChannelEntity channel = new ChannelEntity();
        channel.setId(10L);
        channel.setAiMode("auto_reply");

        MessageEntity msg = new MessageEntity();
        msg.setId(501L);
        msg.setContent("麻烦给我转人工客服处理");

        when(convMapper.selectById(500L)).thenReturn(conv);
        when(convMapper.selectOne(any())).thenReturn(conv);
        when(channelMapper.selectById(10L)).thenReturn(channel);
        when(msgMapper.selectById(501L)).thenReturn(msg);
        when(routing.assignAgent(10L, 20L)).thenReturn(Optional.of(77L));

        AiAssistantService service = new AiAssistantService(
                List.of(provider), new WeftiqProperties(), convMapper, msgMapper, channelMapper,
                interactionMapper, routing, outbound, publisher, directTxTemplate()
        );
        try {
            service.handleAutoReplySafely(500L, 501L);

            assertThat(conv.getStatus()).isEqualTo("open");
            assertThat(conv.getHandlingMode()).isEqualTo("human");
            assertThat(conv.getAssigneeAgentId()).isEqualTo(77L);
            verify(provider, never()).generate(any());
            verify(outbound, times(1)).sendFromAi(any(SendAiMessageCommand.class));

            ArgumentCaptor<AiInteractionEntity> captor = ArgumentCaptor.forClass(AiInteractionEntity.class);
            verify(interactionMapper).insert(captor.capture());
            assertThat(captor.getValue().getHandoffTriggered()).isTrue();
            assertThat(captor.getValue().getHandoffReason()).isEqualTo("keyword");
        } finally {
            service.destroy();
        }
    }

    private static TransactionTemplate directTxTemplate() {
        return new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(null);
            }
        };
    }
}
