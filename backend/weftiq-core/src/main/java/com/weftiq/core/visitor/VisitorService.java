package com.weftiq.core.visitor;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.VisitorEntity;
import com.weftiq.core.persistence.entity.VisitorIdentityEntity;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.core.persistence.mapper.VisitorMapper;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * 访客档案查询、资料编辑及历史会话回溯服务。
 */
public class VisitorService {

    private static final int MAX_ATTRIBUTES = 20;

    private final VisitorMapper visitorMapper;
    private final VisitorIdentityMapper visitorIdentityMapper;
    private final ConversationMapper conversationMapper;
    private final ChannelMapper channelMapper;

    public VisitorService(
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ConversationMapper conversationMapper,
            ChannelMapper channelMapper
    ) {
        this.visitorMapper = visitorMapper;
        this.visitorIdentityMapper = visitorIdentityMapper;
        this.conversationMapper = conversationMapper;
        this.channelMapper = channelMapper;
    }

    public VisitorProfile getVisitorProfile(Long visitorId, int historyLimit) {
        VisitorEntity visitor = visitorMapper.selectById(visitorId);
        if (visitor == null) {
            throw new WeftiqException(ErrorCode.VISITOR_NOT_FOUND, "访客档案不存在: " + visitorId);
        }

        int safeLimit = Math.min(Math.max(historyLimit, 1), 50);
        List<VisitorIdentityEntity> identities = visitorIdentityMapper.selectList(
                new LambdaQueryWrapper<VisitorIdentityEntity>()
                        .eq(VisitorIdentityEntity::getVisitorId, visitorId)
                        .orderByAsc(VisitorIdentityEntity::getCreatedAt)
        );
        List<ConversationEntity> conversations = conversationMapper.selectList(
                new LambdaQueryWrapper<ConversationEntity>()
                        .eq(ConversationEntity::getVisitorId, visitorId)
                        .orderByDesc(ConversationEntity::getCreatedAt)
                        .last("LIMIT " + safeLimit)
        );

        Set<Long> channelIds = new HashSet<>();
        identities.forEach(item -> channelIds.add(item.getChannelId()));
        conversations.forEach(item -> channelIds.add(item.getChannelId()));

        Map<Long, ChannelEntity> channelMap = channelIds.isEmpty()
                ? Map.of()
                : channelMapper.selectByIds(channelIds).stream()
                .collect(Collectors.toMap(ChannelEntity::getId, Function.identity()));

        return new VisitorProfile(visitor, identities, conversations, channelMap);
    }

    @Transactional
    public VisitorEntity updateVisitorProfile(Long visitorId, UpdateVisitorCommand command) {
        VisitorEntity visitor = visitorMapper.selectById(visitorId);
        if (visitor == null) {
            throw new WeftiqException(ErrorCode.VISITOR_NOT_FOUND, "访客档案不存在: " + visitorId);
        }

        if (command.displayName() != null) {
            String trimmedName = command.displayName().trim();
            if (trimmedName.isEmpty()) {
                throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "访客昵称不能为空");
            }
            if (trimmedName.length() > 100) {
                throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "访客昵称长度不能超过 100 个字符");
            }
            visitor.setDisplayName(trimmedName);
        }
        if (command.phone() != null) {
            String trimmedPhone = command.phone().trim();
            if (trimmedPhone.length() > 32) {
                throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "手机号长度不能超过 32 个字符");
            }
            visitor.setPhone(trimmedPhone.isEmpty() ? null : trimmedPhone);
        }
        if (command.email() != null) {
            String trimmedEmail = command.email().trim();
            if (trimmedEmail.length() > 128) {
                throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "邮箱长度不能超过 128 个字符");
            }
            visitor.setEmail(trimmedEmail.isEmpty() ? null : trimmedEmail);
        }
        if (command.attributes() != null) {
            Map<String, Object> sanitized = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : command.attributes().entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()) {
                    continue;
                }
                String key = entry.getKey().trim();
                if (key.length() > 40) {
                    throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "自定义属性名长度不能超过 40 个字符");
                }
                Object val = entry.getValue();
                if (val == null) {
                    continue;
                }
                String strVal = String.valueOf(val).trim();
                if (strVal.isEmpty()) {
                    continue;
                }
                if (strVal.length() > 500) {
                    throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "自定义属性值长度不能超过 500 个字符");
                }
                sanitized.put(key, strVal);
            }
            if (sanitized.size() > MAX_ATTRIBUTES) {
                throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "自定义属性最多支持 " + MAX_ATTRIBUTES + " 项");
            }
            visitor.setAttributes(sanitized);
        }

        visitorMapper.updateById(visitor);
        return visitor;
    }

    public record UpdateVisitorCommand(
            String displayName,
            String phone,
            String email,
            Map<String, Object> attributes
    ) {
    }

    public record VisitorProfile(
            VisitorEntity visitor,
            List<VisitorIdentityEntity> identities,
            List<ConversationEntity> conversations,
            Map<Long, ChannelEntity> channelMap
    ) {
    }
}
