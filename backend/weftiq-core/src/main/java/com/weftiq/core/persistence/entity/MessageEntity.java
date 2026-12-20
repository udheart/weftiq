package com.weftiq.core.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.time.LocalDateTime;
import java.util.Map;
import lombok.Data;

@Data
@TableName(value = "messages", autoResultMap = true)
public class MessageEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long conversationId;

    private Long seq;

    private String clientMsgId;

    private String externalMsgId;

    private String senderType;

    private Long senderId;

    private String visibility;

    private String msgType;

    private String content;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> payload;

    private String deliveryStatus;

    private String failureReason;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
