package com.weftiq.server.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.conversation.ConversationService;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.OutboundMessageService;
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
import com.weftiq.core.visitor.VisitorService;
import com.weftiq.core.visitor.VisitorService.UpdateVisitorCommand;
import com.weftiq.core.visitor.VisitorService.VisitorProfile;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.message.DeliveryResult;
import com.weftiq.spi.message.OutboundMessage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 访客档案编辑/历史回溯、失败消息重试与双向已读回执单元测试。
 */
class VisitorAndRealtimeTests {

    @Test
    void visitorProfileLoadsHistoryAndSanitizesUpdates() {
        VisitorMapper visitorMapper = mock(VisitorMapper.class);
        VisitorIdentityMapper identityMapper = mock(VisitorIdentityMapper.class);
        ConversationMapper convMapper = mock(ConversationMapper.class);
        ChannelMapper channelMapper = mock(ChannelMapper.class);

        VisitorEntity visitor = new VisitorEntity();
        visitor.setId(500L);
        visitor.setDisplayName("访客 #0500");

        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setVisitorId(500L);
        identity.setChannelId(10L);
        identity.setExternalUid("web-u-1");

        ConversationEntity historyConv = new ConversationEntity();
        historyConv.setId(900L);
        historyConv.setChannelId(10L);
        historyConv.setVisitorId(500L);
        historyConv.setStatus("resolved");
        historyConv.setLastSeq(8L);

        ChannelEntity channel = new ChannelEntity();
        channel.setId(10L);
        channel.setChannelType("web_widget");
        channel.setName("品牌官网");

        when(visitorMapper.selectById(500L)).thenReturn(visitor);
        when(identityMapper.selectList(any())).thenReturn(List.of(identity));
        when(convMapper.selectList(any())).thenReturn(List.of(historyConv));
        when(channelMapper.selectByIds(any())).thenReturn(List.of(channel));

        VisitorService service = new VisitorService(visitorMapper, identityMapper, convMapper, channelMapper);
        VisitorProfile profile = service.getVisitorProfile(500L, 10);
        assertThat(profile.visitor().getDisplayName()).isEqualTo("访客 #0500");
        assertThat(profile.identities()).hasSize(1);
        assertThat(profile.conversations()).hasSize(1);
        assertThat(profile.channelMap().get(10L).getName()).isEqualTo("品牌官网");

        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put(" note ", " 重点大客户 ");
        attrs.put("公司", "织脉科技");
        attrs.put("   ", "忽略空键");
        attrs.put("空值键", "   ");

        VisitorEntity updated = service.updateVisitorProfile(500L, new UpdateVisitorCommand(
                " 张三 ",
                " 13800138000 ",
                " zhangsan@example.com ",
                attrs
        ));
        assertThat(updated.getDisplayName()).isEqualTo("张三");
        assertThat(updated.getPhone()).isEqualTo("13800138000");
        assertThat(updated.getEmail()).isEqualTo("zhangsan@example.com");
        assertThat(updated.getAttributes()).containsExactly(
                Map.entry("note", "重点大客户"),
                Map.entry("公司", "织脉科技")
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void retryFailedOutboundMessageReusesOriginalMessage() {
        ConversationMapper convMapper = mock(ConversationMapper.class);
        MessageMapper msgMapper = mock(MessageMapper.class);
        AgentMapper agentMapper = mock(AgentMapper.class);
        ChannelMapper channelMapper = mock(ChannelMapper.class);
        VisitorIdentityMapper identityMapper = mock(VisitorIdentityMapper.class);
        RealtimeEventPublisher publisher = mock(RealtimeEventPublisher.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> ((TransactionCallback<Object>) inv.getArgument(0)).doInTransaction(null));

        AgentEntity agent = new AgentEntity();
        agent.setId(1L);
        when(agentMapper.selectById(1L)).thenReturn(agent);

        ConversationEntity conv = new ConversationEntity();
        conv.setId(100L);
        conv.setChannelId(10L);
        conv.setVisitorId(500L);
        conv.setAssigneeAgentId(1L);
        conv.setStatus("open");
        conv.setLastSeq(3L);
        when(convMapper.selectOne(any())).thenReturn(conv);

        ChannelEntity channel = new ChannelEntity();
        channel.setId(10L);
        channel.setChannelType("webhook");
        channel.setEnabled(true);
        when(channelMapper.selectById(10L)).thenReturn(channel);

        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setChannelId(10L);
        identity.setVisitorId(500L);
        identity.setExternalUid("ext-u-1");
        when(identityMapper.selectOne(any())).thenReturn(identity);

        MessageEntity failedMsg = new MessageEntity();
        failedMsg.setId(700L);
        failedMsg.setConversationId(100L);
        failedMsg.setSeq(3L);
        failedMsg.setSenderType("agent");
        failedMsg.setSenderId(1L);
        failedMsg.setMsgType("text");
        failedMsg.setContent("重试测试消息");
        failedMsg.setPayload(Map.of("text", "重试测试消息"));
        failedMsg.setDeliveryStatus("failed");
        failedMsg.setFailureReason("Webhook 超时");
        when(msgMapper.selectById(700L)).thenReturn(failedMsg);

        ChannelAdapter adapter = new ChannelAdapter() {
            @Override
            public String getChannelType() {
                return "webhook";
            }

            @Override
            public String getDisplayName() {
                return "Webhook";
            }

            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public DeliveryResult send(OutboundMessage message) {
                assertThat(message.messageId()).isEqualTo(700L);
                assertThat(message.content()).isEqualTo("重试测试消息");
                return DeliveryResult.ok("ext-ack-99");
            }
        };

        OutboundMessageService service = new OutboundMessageService(
                convMapper, msgMapper, agentMapper, channelMapper, identityMapper,
                List.of(adapter), publisher, tx, new ObjectMapper()
        );

        MessageEntity retried = service.retryMessage(100L, 700L, 1L);
        assertThat(retried.getId()).isEqualTo(700L);
        assertThat(retried.getSeq()).isEqualTo(3L);
        assertThat(retried.getDeliveryStatus()).isEqualTo("sent");
        assertThat(retried.getExternalMsgId()).isEqualTo("ext-ack-99");
        assertThat(retried.getFailureReason()).isNull();

        assertThatThrownBy(() -> service.retryMessage(100L, 700L, 1L))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getCode())
                        .isEqualTo(ErrorCode.MESSAGE_RETRY_NOT_ALLOWED.getCode()));
    }

    @Test
    void readReceiptsNotifyOppositeSide() {
        ConversationMapper convMapper = mock(ConversationMapper.class);
        VisitorIdentityMapper identityMapper = mock(VisitorIdentityMapper.class);
        RealtimeEventPublisher publisher = mock(RealtimeEventPublisher.class);

        ConversationEntity conv = new ConversationEntity();
        conv.setId(200L);
        conv.setChannelId(10L);
        conv.setVisitorId(500L);
        conv.setAssigneeAgentId(1L);
        conv.setStatus("open");
        conv.setLastSeq(6L);
        conv.setUnreadAgentCount(2);
        conv.setUnreadVisitorCount(3);

        VisitorIdentityEntity identity = new VisitorIdentityEntity();
        identity.setChannelId(10L);
        identity.setVisitorId(500L);
        identity.setExternalUid("web-u-200");

        when(convMapper.selectOne(any())).thenReturn(conv);
        when(identityMapper.selectOne(any())).thenReturn(identity);

        ConversationService service = new ConversationService(
                convMapper,
                mock(MessageMapper.class),
                mock(VisitorMapper.class),
                identityMapper,
                mock(ChannelMapper.class),
                mock(AgentMapper.class),
                publisher
        );

        service.markReadByAgent(200L);
        assertThat(conv.getUnreadAgentCount()).isEqualTo(0);
        ArgumentCaptor<RealtimeEvent> visitorEventCaptor = ArgumentCaptor.forClass(RealtimeEvent.class);
        verify(publisher).publishToVisitor(eq(10L), eq("web-u-200"), visitorEventCaptor.capture());
        assertThat(visitorEventCaptor.getValue().type()).isEqualTo("conversation.read");

        Optional<ConversationEntity> afterVisitorRead = service.markReadByVisitor(10L, "web-u-200", 200L);
        assertThat(afterVisitorRead).isPresent();
        assertThat(conv.getUnreadVisitorCount()).isEqualTo(0);
    }
}
