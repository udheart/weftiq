package com.weftiq.server.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.weftiq.core.agent.AgentService;
import com.weftiq.core.channel.ChannelService;
import com.weftiq.core.channel.ChannelService.UpdateChannelCommand;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 坐席改密/重置密码与渠道编辑启停单元测试。
 */
class AdminOpsTests {

    @Test
    void agentChangeOwnPasswordAndAdminReset() {
        AgentMapper agentMapper = mock(AgentMapper.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        AgentService service = new AgentService(agentMapper, encoder);

        AgentEntity agent = new AgentEntity();
        agent.setId(101L);
        agent.setUsername("kefu01");
        agent.setPasswordHash(encoder.encode("OldPass123"));
        when(agentMapper.selectById(101L)).thenReturn(agent);

        assertThatThrownBy(() -> service.changeOwnPassword(101L, "WrongOld", "NewPass123"))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getCode()).isEqualTo(ErrorCode.AUTH_INVALID_CREDENTIALS.getCode()));

        service.changeOwnPassword(101L, "OldPass123", "NewPass456");
        assertThat(encoder.matches("NewPass456", agent.getPasswordHash())).isTrue();

        service.resetPassword(101L, "ResetPass789");
        assertThat(encoder.matches("ResetPass789", agent.getPasswordHash())).isTrue();
        verify(agentMapper, org.mockito.Mockito.times(2)).updateById(agent);
    }

    @Test
    void channelUpdateMergesConfigAndValidatesAiMode() {
        ChannelMapper channelMapper = mock(ChannelMapper.class);
        ChannelService service = new ChannelService(channelMapper);

        ChannelEntity channel = new ChannelEntity();
        channel.setId(201L);
        channel.setChannelType("web_widget");
        channel.setChannelKey("demo_web");
        channel.setName("旧名称");
        channel.setAiMode("copilot");
        channel.setConfig(new LinkedHashMap<>(Map.of("welcome", "旧欢迎语", "theme", "slate")));
        channel.setEnabled(true);
        when(channelMapper.selectById(201L)).thenReturn(channel);

        ChannelEntity updated = service.updateChannel(
                201L,
                new UpdateChannelCommand("官网主客服", "auto_reply", Map.of("welcome", "新欢迎语"), false)
        );
        assertThat(updated.getName()).isEqualTo("官网主客服");
        assertThat(updated.getAiMode()).isEqualTo("auto_reply");
        assertThat(updated.getEnabled()).isFalse();
        assertThat(updated.getConfig()).containsEntry("welcome", "新欢迎语").containsEntry("theme", "slate");

        assertThatThrownBy(() -> service.updateChannel(201L, new UpdateChannelCommand(null, "invalid_mode", null, null)))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getCode()).isEqualTo(ErrorCode.CHANNEL_INVALID_AI_MODE.getCode()));
    }
}
