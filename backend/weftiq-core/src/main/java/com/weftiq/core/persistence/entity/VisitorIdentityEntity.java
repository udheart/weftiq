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
@TableName(value = "visitor_identities", autoResultMap = true)
public class VisitorIdentityEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long visitorId;

    private Long channelId;

    private String externalUid;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> meta;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
