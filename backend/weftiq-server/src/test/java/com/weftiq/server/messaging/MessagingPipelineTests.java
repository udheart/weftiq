package com.weftiq.server.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.InboundMessageService;
import com.weftiq.core.messaging.InboundMessageService.InboundReceiveResult;
import com.weftiq.core.messaging.OutboundMessageService;
import com.weftiq.core.messaging.OutboundMessageService.SendAgentMessageCommand;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.entity.VisitorEntity;
import com.weftiq.core.persistence.entity.VisitorIdentityEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.core.persistence.mapper.VisitorMapper;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.InboundMessage;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.OutboundMessage;
import com.weftiq.spi.message.ReplyWindowPolicy;
import com.weftiq.spi.message.TextPayload;
import com.weftiq.spi.routing.ConversationRoutingStrategy;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 统一入出站核心流水线单元测试（验证幂等防重、48h 回复窗口/配额拦截与状态回写）。
 */
class MessagingPipelineTests {

    private ChannelMapper channelMapper;
    private VisitorMapper visitorMapper;
    private VisitorIdentityMapper visitorIdentityMapper;
    private ConversationMapper conversationMapper;
    private MessageMapper messageMapper;
    private AgentMapper agentMapper;
    private ConversationRoutingStrategy routingStrategy;
    private RealtimeEventPublisher eventPublisher;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        channelMapper = mock(ChannelMapper.class);
        visitorMapper = mock(VisitorMapper.class);
        visitorIdentityMapper = mock(VisitorIdentityMapper.class);
        conversationMapper = mock(ConversationMapper.class);
        messageMapper = mock(MessageMapper.class);
        agentMapper = mock(AgentMapper.class);
        routingStrategy = mock(ConversationRoutingStrategy.class);
        eventPublisher = mock(RealtimeEventPublisher.class);
        objectMapper = new ObjectMapper();
    }

    @Test
    void inboundDeduplicatesByClientMsgId() {
        ChannelEntity channel = enabledChannel(10L, "web_widget");
        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setVisitorId(20L);
        identity.setChannelId(10L);
        identity.setExternalUid("v-001");

        VisitorEntity visitor = new VisitorEntity();
        visitor.setId(20L);
        visitor.setDisplayName("访客 #001");

        ConversationEntity conv = new ConversationEntity();
        conv.setId(30L);
        conv.setChannelId(10L);
        conv.setVisitorId(20L);
        conv.setStatus("open");
        conv.setLastSeq(1L);

        MessageEntity existingMsg = new MessageEntity();
        existingMsg.setId(40L);
        existingMsg.setConversationId(30L);
        existingMsg.setSeq(1L);
        existingMsg.setClientMsgId("c-dup-1");

        when(channelMapper.selectById(10L)).thenReturn(channel);
        when(visitorIdentityMapper.selectOne(any())).thenReturn(identity);
        when(visitorMapper.selectOne(any())).thenReturn(visitor);
        when(conversationMapper.selectOne(any())).thenReturn(conv);
        when(messageMapper.selectOne(any())).thenReturn(existingMsg);

        InboundMessageService service = new InboundMessageService(
                channelMapper, visitorMapper, visitorIdentityMapper, conversationMapper,
                messageMapper, routingStrategy, eventPublisher, objectMapper
        );

        InboundReceiveResult result = service.receive(new InboundMessage(
                10L, "web_widget", "v-001", null, null, "c-dup-1",
                MessageType.TEXT, "重复消息", new TextPayload("重复消息"),
                null, null, null, Instant.now()
        ));

        assertThat(result.deduplicated()).isTrue();
        assertThat(result.message().getId()).isEqualTo(40L);
        verify(messageMapper, never()).insert(any(MessageEntity.class));
        verify(eventPublisher, never()).publishToAgents(any(), any());
    }

    @Test
    void inboundRefreshesReplyWindowAndPublishesEvents() {
        ChannelEntity channel = enabledChannel(10L, "wecom_kf");
        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setVisitorId(20L);
        identity.setChannelId(10L);
        identity.setExternalUid("wx-001");

        VisitorEntity visitor = new VisitorEntity();
        visitor.setId(20L);

        ConversationEntity conv = new ConversationEntity();
        conv.setId(30L);
        conv.setChannelId(10L);
        conv.setVisitorId(20L);
        conv.setAssigneeAgentId(99L);
        conv.setStatus("open");
        conv.setLastSeq(0L);
        conv.setUnreadAgentCount(0);

        when(channelMapper.selectById(10L)).thenReturn(channel);
        when(visitorIdentityMapper.selectOne(any())).thenReturn(identity);
        when(visitorMapper.selectOne(any())).thenReturn(visitor);
        when(conversationMapper.selectOne(any())).thenReturn(conv);
        when(messageMapper.selectOne(any())).thenReturn(null);
        when(messageMapper.insert(any(MessageEntity.class))).thenAnswer(inv -> {
            MessageEntity entity = inv.getArgument(0);
            entity.setId(41L);
            entity.setCreatedAt(LocalDateTime.now());
            return 1;
        });

        InboundMessageService service = new InboundMessageService(
                channelMapper, visitorMapper, visitorIdentityMapper, conversationMapper,
                messageMapper, routingStrategy, eventPublisher, objectMapper
        );

        Instant deadline = Instant.now().plusSeconds(48 * 3600);
        InboundReceiveResult result = service.receive(new InboundMessage(
                10L, "wecom_kf", "wx-001", null, "ext-1", null,
                MessageType.TEXT, "请问发货了吗？", new TextPayload("请问发货了吗？"),
                new ReplyWindowPolicy(deadline, 5), null, null, Instant.now()
        ));

        assertThat(result.deduplicated()).isFalse();
        assertThat(result.message().getSeq()).isEqualTo(1L);
        assertThat(conv.getLastSeq()).isEqualTo(1L);
        assertThat(conv.getUnreadAgentCount()).isEqualTo(1);
        assertThat(conv.getReplyDeadlineAt()).isNotNull();
        assertThat(conv.getReplyQuotaRemaining()).isEqualTo(5);
        verify(eventPublisher, times(2)).publishToAgents(eq(99L), any(RealtimeEvent.class));
    }

    @Test
    void outboundRejectsExpiredReplyWindow() {
        AgentEntity agent = new AgentEntity();
        agent.setId(99L);

        ConversationEntity conv = new ConversationEntity();
        conv.setId(30L);
        conv.setStatus("open");
        conv.setReplyDeadlineAt(LocalDateTime.now().minusMinutes(5));

        when(agentMapper.selectById(99L)).thenReturn(agent);
        when(conversationMapper.selectOne(any())).thenReturn(conv);

        ChannelAdapter adapter = mock(ChannelAdapter.class);
        when(adapter.isEnabled()).thenReturn(true);
        when(adapter.getChannelType()).thenReturn("wecom_kf");

        OutboundMessageService service = createOutboundService(List.of(adapter));

        assertThatThrownBy(() -> service.sendFromAgent(new SendAgentMessageCommand(
                30L, 99L, "c-1", MessageType.TEXT, "您好", new TextPayload("您好")
        )))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> {
                    WeftiqException we = (WeftiqException) ex;
                    assertThat(we.getCode()).isEqualTo(ErrorCode.REPLY_WINDOW_EXPIRED.getCode());
                    assertThat(we.getHttpStatus()).isEqualTo(422);
                });

        verify(adapter, never()).send(any(OutboundMessage.class));
    }

    @Test
    void outboundRoutesToAdapterAndDecrementsQuota() {
        AgentEntity agent = new AgentEntity();
        agent.setId(99L);

        ChannelEntity channel = enabledChannel(10L, "wecom_kf");
        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setChannelId(10L);
        identity.setVisitorId(20L);
        identity.setExternalUid("wx-001");
        identity.setMeta(Map.of("openKfId", "wk-123"));

        ConversationEntity conv = new ConversationEntity();
        conv.setId(30L);
        conv.setChannelId(10L);
        conv.setVisitorId(20L);
        conv.setAssigneeAgentId(99L);
        conv.setStatus("open");
        conv.setLastSeq(1L);
        conv.setUnreadAgentCount(1);
        conv.setUnreadVisitorCount(0);
        conv.setReplyDeadlineAt(LocalDateTime.now().plusHours(24));
        conv.setReplyQuotaRemaining(5);

        MessageEntity stored = new MessageEntity();
        when(agentMapper.selectById(99L)).thenReturn(agent);
        when(conversationMapper.selectOne(any())).thenReturn(conv);
        when(channelMapper.selectById(10L)).thenReturn(channel);
        when(visitorIdentityMapper.selectOne(any())).thenReturn(identity);
        when(messageMapper.selectOne(any())).thenReturn(null);
        when(messageMapper.insert(any(MessageEntity.class))).thenAnswer(inv -> {
            MessageEntity entity = inv.getArgument(0);
            entity.setId(55L);
            entity.setCreatedAt(LocalDateTime.now());
            stored.setId(entity.getId());
            stored.setConversationId(entity.getConversationId());
            stored.setSeq(entity.getSeq());
            stored.setDeliveryStatus(entity.getDeliveryStatus());
            stored.setContent(entity.getContent());
            return 1;
        });
        when(messageMapper.selectById(55L)).thenReturn(stored);

        ChannelAdapter adapter = mock(ChannelAdapter.class);
        when(adapter.isEnabled()).thenReturn(true);
        when(adapter.getChannelType()).thenReturn("wecom_kf");
        when(adapter.send(any(OutboundMessage.class))).thenReturn(DeliveryResult.ok("wx-msg-999"));

        OutboundMessageService service = createOutboundService(List.of(adapter));

        MessageEntity result = service.sendFromAgent(new SendAgentMessageCommand(
                30L, 99L, "agent-c-1", MessageType.TEXT, "马上为您核实", new TextPayload("马上为您核实")
        ));

        assertThat(result.getDeliveryStatus()).isEqualTo("sent");
        assertThat(result.getExternalMsgId()).isEqualTo("wx-msg-999");
        assertThat(conv.getFirstResponseAt()).isNotNull();
        assertThat(conv.getReplyQuotaRemaining()).isEqualTo(4);
        verify(adapter, times(1)).send(any(OutboundMessage.class));
        verify(eventPublisher, times(3)).publishToAgents(eq(99L), any(RealtimeEvent.class));
    }

    @Test
    void inboundCleansOrphanVisitorOnConcurrentIdentityInsert() {
        ChannelEntity channel = enabledChannel(10L, "web_widget");
        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setVisitorId(20L);
        identity.setChannelId(10L);
        identity.setExternalUid("v-race");

        VisitorEntity existingVisitor = new VisitorEntity();
        existingVisitor.setId(20L);
        existingVisitor.setDisplayName("已落库访客");

        ConversationEntity conv = new ConversationEntity();
        conv.setId(30L);
        conv.setChannelId(10L);
        conv.setVisitorId(20L);
        conv.setStatus("open");
        conv.setLastSeq(0L);
        conv.setUnreadAgentCount(0);

        when(channelMapper.selectById(10L)).thenReturn(channel);
        when(visitorIdentityMapper.selectOne(any())).thenReturn(null, identity);
        when(visitorMapper.insert(any(VisitorEntity.class))).thenAnswer(inv -> {
            VisitorEntity entity = inv.getArgument(0);
            entity.setId(201L);
            return 1;
        });
        when(visitorIdentityMapper.insert(any(VisitorIdentityEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry for uk_visitor_identities_channel_uid"));
        when(visitorMapper.selectOne(any())).thenReturn(existingVisitor);
        when(conversationMapper.selectOne(any())).thenReturn(conv);
        when(messageMapper.selectOne(any())).thenReturn(null);
        when(messageMapper.insert(any(MessageEntity.class))).thenAnswer(inv -> {
            MessageEntity entity = inv.getArgument(0);
            entity.setId(60L);
            entity.setCreatedAt(LocalDateTime.now());
            return 1;
        });

        InboundMessageService service = new InboundMessageService(
                channelMapper, visitorMapper, visitorIdentityMapper, conversationMapper,
                messageMapper, routingStrategy, eventPublisher, objectMapper
        );

        InboundReceiveResult result = service.receive(new InboundMessage(
                10L, "web_widget", "v-race", null, "ext-race-1", null,
                MessageType.TEXT, "并发首次消息", new TextPayload("并发首次消息"),
                null, null, null, Instant.now()
        ));

        verify(visitorMapper).deleteById(201L);
        assertThat(result.conversation().getId()).isEqualTo(30L);
        assertThat(result.message().getConversationId()).isEqualTo(30L);
        assertThat(result.message().getSenderId()).isEqualTo(20L);
    }

    @Test
    void inboundReusesExistingConversationOnActiveUniqueKeyConflict() {
        ChannelEntity channel = enabledChannel(10L, "web_widget");
        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setVisitorId(20L);
        identity.setChannelId(10L);
        identity.setExternalUid("v-conv-race");

        VisitorEntity visitor = new VisitorEntity();
        visitor.setId(20L);

        ConversationEntity winnerConv = new ConversationEntity();
        winnerConv.setId(30L);
        winnerConv.setChannelId(10L);
        winnerConv.setVisitorId(20L);
        winnerConv.setStatus("open");
        winnerConv.setLastSeq(1L);
        winnerConv.setUnreadAgentCount(1);

        when(channelMapper.selectById(10L)).thenReturn(channel);
        when(visitorIdentityMapper.selectOne(any())).thenReturn(identity);
        when(visitorMapper.selectOne(any())).thenReturn(visitor);
        when(routingStrategy.assignAgent(10L, 20L)).thenReturn(Optional.empty());
        when(conversationMapper.selectOne(any())).thenReturn(null, winnerConv);
        when(conversationMapper.insert(any(ConversationEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry for uk_conv_channel_visitor_active"));
        when(messageMapper.selectOne(any())).thenReturn(null);
        when(messageMapper.insert(any(MessageEntity.class))).thenAnswer(inv -> {
            MessageEntity entity = inv.getArgument(0);
            entity.setId(61L);
            entity.setCreatedAt(LocalDateTime.now());
            return 1;
        });

        InboundMessageService service = new InboundMessageService(
                channelMapper, visitorMapper, visitorIdentityMapper, conversationMapper,
                messageMapper, routingStrategy, eventPublisher, objectMapper
        );

        InboundReceiveResult result = service.receive(new InboundMessage(
                10L, "web_widget", "v-conv-race", null, "ext-race-2", null,
                MessageType.TEXT, "并发创建会话消息", new TextPayload("并发创建会话消息"),
                null, null, null, Instant.now()
        ));

        assertThat(result.conversation().getId()).isEqualTo(30L);
        assertThat(result.message().getSeq()).isEqualTo(2L);
        verify(conversationMapper, times(2)).selectOne(any());
    }

    private OutboundMessageService createOutboundService(List<ChannelAdapter> adapters) {
        TransactionTemplate txTemplate = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(null);
            }
        };
        return new OutboundMessageService(
                conversationMapper, messageMapper, agentMapper, channelMapper,
                visitorIdentityMapper, adapters, eventPublisher, txTemplate, objectMapper
        );
    }

    private static ChannelEntity enabledChannel(Long id, String channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setChannelType(channelType);
        channel.setChannelKey("key-" + id);
        channel.setName("测试渠道");
        channel.setAiMode("copilot");
        channel.setEnabled(true);
        return channel;
    }
}
