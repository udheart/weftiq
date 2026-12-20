package com.weftiq.core.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

@Data
@TableName(value = "conversations", autoResultMap = true)
public class ConversationEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long channelId;

    private Long visitorId;

    private Long assigneeAgentId;

    private String externalConversationId;

    private String status;

    private String handlingMode;

    private Integer priority;

    private String subject;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> tags;

    private Long lastSeq;

    private Long lastMessageId;

    private String lastMessagePreview;

    private LocalDateTime lastMessageAt;

    private LocalDateTime replyDeadlineAt;

    private Integer replyQuotaRemaining;

    private Integer unreadAgentCount;

    private Integer unreadVisitorCount;

    private LocalDateTime firstResponseAt;

    private LocalDateTime resolvedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
