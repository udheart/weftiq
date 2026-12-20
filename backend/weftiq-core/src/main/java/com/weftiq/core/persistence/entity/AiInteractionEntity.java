package com.weftiq.core.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
@TableName(value = "ai_interactions", autoResultMap = true)
public class AiInteractionEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long conversationId;

    private Long triggerMessageId;

    private Long replyMessageId;

    private Long agentId;

    private String mode;

    private String providerId;

    private String modelName;

    private String inputText;

    private String outputText;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Map<String, Object>> citations;

    private BigDecimal confidence;

    private String adoptionStatus;

    private Boolean handoffTriggered;

    private String handoffReason;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer latencyMs;

    private String status;

    private String errorMessage;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
