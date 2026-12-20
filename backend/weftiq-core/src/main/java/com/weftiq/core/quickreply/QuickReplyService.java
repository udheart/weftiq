package com.weftiq.core.quickreply;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.QuickReplyEntity;
import com.weftiq.core.persistence.mapper.QuickReplyMapper;
import java.util.List;
import java.util.Locale;

/**
 * 坐席快捷回复短语管理服务。
 */
public class QuickReplyService {

    private final QuickReplyMapper quickReplyMapper;

    public QuickReplyService(QuickReplyMapper quickReplyMapper) {
        this.quickReplyMapper = quickReplyMapper;
    }

    public List<QuickReplyEntity> listQuickReplies(String keyword) {
        LambdaQueryWrapper<QuickReplyEntity> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String q = keyword.trim();
            wrapper.and(w -> w.like(QuickReplyEntity::getShortcut, q)
                    .or().like(QuickReplyEntity::getTitle, q)
                    .or().like(QuickReplyEntity::getContent, q)
                    .or().like(QuickReplyEntity::getCategory, q));
        }
        wrapper.orderByDesc(QuickReplyEntity::getUpdatedAt);
        return quickReplyMapper.selectList(wrapper);
    }

    public QuickReplyEntity createQuickReply(CreateQuickReplyCommand command) {
        String shortcut = normalizeShortcut(command.shortcut());
        ensureShortcutUnique(shortcut, null);

        QuickReplyEntity entity = new QuickReplyEntity();
        entity.setShortcut(shortcut);
        entity.setTitle(command.title().trim());
        entity.setContent(command.content().trim());
        entity.setCategory(normalizeBlankToNull(command.category()));
        entity.setCreatedBy(command.createdBy());
        quickReplyMapper.insert(entity);
        return entity;
    }

    public QuickReplyEntity updateQuickReply(Long id, UpdateQuickReplyCommand command) {
        QuickReplyEntity existing = getById(id);
        if (command.shortcut() != null && !command.shortcut().isBlank()) {
            String shortcut = normalizeShortcut(command.shortcut());
            if (!shortcut.equals(existing.getShortcut())) {
                ensureShortcutUnique(shortcut, id);
                existing.setShortcut(shortcut);
            }
        }
        if (command.title() != null && !command.title().isBlank()) {
            existing.setTitle(command.title().trim());
        }
        if (command.content() != null && !command.content().isBlank()) {
            existing.setContent(command.content().trim());
        }
        if (command.category() != null) {
            existing.setCategory(normalizeBlankToNull(command.category()));
        }
        quickReplyMapper.updateById(existing);
        return existing;
    }

    public void deleteQuickReply(Long id) {
        QuickReplyEntity existing = getById(id);
        quickReplyMapper.deleteById(existing.getId());
    }

    private QuickReplyEntity getById(Long id) {
        QuickReplyEntity entity = quickReplyMapper.selectById(id);
        if (entity == null) {
            throw new WeftiqException(ErrorCode.QUICK_REPLY_NOT_FOUND);
        }
        return entity;
    }

    private void ensureShortcutUnique(String shortcut, Long excludeId) {
        LambdaQueryWrapper<QuickReplyEntity> wrapper = new LambdaQueryWrapper<QuickReplyEntity>()
                .eq(QuickReplyEntity::getShortcut, shortcut);
        if (excludeId != null) {
            wrapper.ne(QuickReplyEntity::getId, excludeId);
        }
        Long count = quickReplyMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new WeftiqException(ErrorCode.QUICK_REPLY_SHORTCUT_EXISTS, "快捷码已存在: " + shortcut);
        }
    }

    private static String normalizeShortcut(String raw) {
        String cleaned = raw == null ? "" : raw.trim().replaceAll("^/+", "").toLowerCase(Locale.ROOT);
        if (cleaned.isEmpty() || cleaned.length() > 32) {
            throw new WeftiqException(ErrorCode.VALIDATION_ERROR, "快捷码长度需在 1~32 个字符之间");
        }
        return cleaned;
    }

    private static String normalizeBlankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record CreateQuickReplyCommand(
            String shortcut,
            String title,
            String content,
            String category,
            Long createdBy
    ) {
    }

    public record UpdateQuickReplyCommand(
            String shortcut,
            String title,
            String content,
            String category
    ) {
    }
}
