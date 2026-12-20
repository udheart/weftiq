package com.weftiq.server.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.weftiq.core.conversation.ConversationService;
import com.weftiq.core.dashboard.DashboardService;
import com.weftiq.core.dashboard.DashboardService.DashboardOverview;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.QuickReplyEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.AiInteractionMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.core.persistence.mapper.QuickReplyMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.core.persistence.mapper.VisitorMapper;
import com.weftiq.core.quickreply.QuickReplyService;
import com.weftiq.core.quickreply.QuickReplyService.CreateQuickReplyCommand;
import com.weftiq.spi.im.RealtimeEventPublisher;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 快捷回复、会话标签清洗与今日概览统计单元测试。
 */
class WorkspaceEnhancementTests {

    @Test
    void quickReplyNormalizesShortcutAndEnforcesUniqueness() {
        QuickReplyMapper mapper = mock(QuickReplyMapper.class);
        QuickReplyService service = new QuickReplyService(mapper);

        when(mapper.selectCount(any())).thenReturn(0L);
        when(mapper.insert(any(QuickReplyEntity.class))).thenAnswer(inv -> {
            QuickReplyEntity e = inv.getArgument(0);
            e.setId(8001L);
            return 1;
        });

        QuickReplyEntity created = service.createQuickReply(
                new CreateQuickReplyCommand("/Hello", "通用问候", "您好，请问有什么可以帮您？", "售前", 1L)
        );
        assertThat(created.getShortcut()).isEqualTo("hello");
        assertThat(created.getCategory()).isEqualTo("售前");

        when(mapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.createQuickReply(
                new CreateQuickReplyCommand("hello", "重复问候", "内容", null, 1L)
        ))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getCode()).isEqualTo(ErrorCode.QUICK_REPLY_SHORTCUT_EXISTS.getCode()));
    }

    @Test
    void conversationTagsSanitizesDuplicatesAndLimitsCount() {
        ConversationMapper convMapper = mock(ConversationMapper.class);
        ConversationService service = new ConversationService(
                convMapper,
                mock(MessageMapper.class),
                mock(VisitorMapper.class),
                mock(VisitorIdentityMapper.class),
                mock(ChannelMapper.class),
                mock(AgentMapper.class),
                mock(RealtimeEventPublisher.class)
        );

        ConversationEntity conv = new ConversationEntity();
        conv.setId(300L);
        when(convMapper.selectOne(any())).thenReturn(conv);

        ConversationEntity updated = service.updateTags(300L, List.of(" VIP ", "售后", "VIP", "   ", "退款咨询"));
        assertThat(updated.getTags()).containsExactly("VIP", "售后", "退款咨询");

        assertThatThrownBy(() -> service.updateTags(300L, List.of("t1", "t2", "t3", "t4", "t5", "t6", "t7", "t8", "t9", "t10", "t11")))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getCode()).isEqualTo(ErrorCode.VALIDATION_ERROR.getCode()));
    }

    @Test
    void dashboardServiceAggregatesCountsCleanly() {
        ConversationMapper convMapper = mock(ConversationMapper.class);
        MessageMapper msgMapper = mock(MessageMapper.class);
        AgentMapper agentMapper = mock(AgentMapper.class);
        ChannelMapper channelMapper = mock(ChannelMapper.class);
        AiInteractionMapper aiMapper = mock(AiInteractionMapper.class);

        when(convMapper.selectCount(any())).thenReturn(12L, 5L, 4L, 2L, 1L);
        when(agentMapper.selectCount(any())).thenReturn(3L, 1L, 5L);
        when(channelMapper.selectCount(any())).thenReturn(2L);
        when(msgMapper.selectCount(any())).thenReturn(68L);
        when(aiMapper.selectCount(any())).thenReturn(10L, 7L);

        DashboardService service = new DashboardService(convMapper, msgMapper, agentMapper, channelMapper, aiMapper);
        DashboardOverview overview = service.getTodayOverview();

        assertThat(overview.todayConversations()).isEqualTo(12L);
        assertThat(overview.todayResolved()).isEqualTo(5L);
        assertThat(overview.openConversations()).isEqualTo(4L);
        assertThat(overview.queuedConversations()).isEqualTo(2L);
        assertThat(overview.botConversations()).isEqualTo(1L);
        assertThat(overview.onlineAgents()).isEqualTo(3L);
        assertThat(overview.totalAgents()).isEqualTo(5L);
        assertThat(overview.todayMessages()).isEqualTo(68L);
        assertThat(overview.todayAiAdopted()).isEqualTo(7L);
    }
}
