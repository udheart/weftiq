package com.weftiq.core.channel;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class ChannelService {

    private static final Set<String> ALLOWED_AI_MODES = Set.of("off", "copilot", "auto_reply");

    private final ChannelMapper channelMapper;

    public ChannelService(ChannelMapper channelMapper) {
        this.channelMapper = channelMapper;
    }

    public List<ChannelEntity> listChannels() {
        return channelMapper.selectList(
                new LambdaQueryWrapper<ChannelEntity>().orderByDesc(ChannelEntity::getCreatedAt)
        );
    }

    public Optional<ChannelEntity> findByChannelKey(String channelKey) {
        ChannelEntity entity = channelMapper.selectOne(
                new LambdaQueryWrapper<ChannelEntity>().eq(ChannelEntity::getChannelKey, channelKey)
        );
        return Optional.ofNullable(entity);
    }

    public ChannelEntity getById(Long id) {
        ChannelEntity entity = channelMapper.selectById(id);
        if (entity == null) {
            throw new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND, "渠道配置不存在: " + id);
        }
        return entity;
    }

    public ChannelEntity updateChannel(Long id, UpdateChannelCommand command) {
        ChannelEntity existing = getById(id);
        if (command.name() != null && !command.name().isBlank()) {
            existing.setName(command.name().trim());
        }
        if (command.aiMode() != null && !command.aiMode().isBlank()) {
            String aiMode = command.aiMode().trim();
            if (!ALLOWED_AI_MODES.contains(aiMode)) {
                throw new WeftiqException(ErrorCode.CHANNEL_INVALID_AI_MODE, "不支持的 AI 协同模式: " + aiMode);
            }
            existing.setAiMode(aiMode);
        }
        if (command.config() != null) {
            Map<String, Object> merged = existing.getConfig() != null
                    ? new LinkedHashMap<>(existing.getConfig())
                    : new LinkedHashMap<>();
            merged.putAll(command.config());
            existing.setConfig(merged);
        }
        if (command.enabled() != null) {
            existing.setEnabled(command.enabled());
        }
        channelMapper.updateById(existing);
        return existing;
    }

    public ChannelEntity createChannel(CreateChannelCommand command) {
        String channelType = command.channelType().trim();
        String channelKey = command.channelKey().trim();
        String aiMode = command.aiMode() == null || command.aiMode().isBlank() ? "copilot" : command.aiMode().trim();
        if (!ALLOWED_AI_MODES.contains(aiMode)) {
            throw new WeftiqException(ErrorCode.CHANNEL_INVALID_AI_MODE, "不支持的 AI 协同模式: " + aiMode);
        }

        Long count = channelMapper.selectCount(
                new LambdaQueryWrapper<ChannelEntity>().eq(ChannelEntity::getChannelKey, channelKey)
        );
        if (count != null && count > 0) {
            throw new WeftiqException(ErrorCode.CHANNEL_KEY_EXISTS, "渠道标识已存在: " + channelKey);
        }

        ChannelEntity entity = new ChannelEntity();
        entity.setChannelType(channelType);
        entity.setChannelKey(channelKey);
        entity.setName(command.name().trim());
        entity.setAiMode(aiMode);
        entity.setConfig(command.config() != null ? new LinkedHashMap<>(command.config()) : new LinkedHashMap<>());
        entity.setEnabled(command.enabled() == null || command.enabled());

        channelMapper.insert(entity);
        return entity;
    }

    public record CreateChannelCommand(
            String channelType,
            String channelKey,
            String name,
            String aiMode,
            Map<String, Object> config,
            Boolean enabled
    ) {
    }

    public record UpdateChannelCommand(
            String name,
            String aiMode,
            Map<String, Object> config,
            Boolean enabled
    ) {
    }
}
