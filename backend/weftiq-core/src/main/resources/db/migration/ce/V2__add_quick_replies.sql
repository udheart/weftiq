-- Weftiq Community Edition: Quick Replies Schema (MySQL 8.0)

CREATE TABLE quick_replies (
    id         BIGINT       NOT NULL COMMENT '快捷回复 ID (Snowflake ASSIGN_ID)',
    shortcut   VARCHAR(32)  NOT NULL COMMENT '快捷触发码（不含前导斜杠，例如 hello / refund）',
    title      VARCHAR(100) NOT NULL COMMENT '标题',
    content    TEXT         NOT NULL COMMENT '回复正文内容',
    category   VARCHAR(64)  NULL     COMMENT '话术分类（如 售前 / 售后 / 物流）',
    created_by BIGINT       NULL     COMMENT '创建人坐席 ID',
    created_at DATETIME(3)  NOT NULL COMMENT '创建时间',
    updated_at DATETIME(3)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_quick_replies_shortcut (shortcut),
    KEY idx_quick_replies_category (category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='坐席快捷回复短语表';
