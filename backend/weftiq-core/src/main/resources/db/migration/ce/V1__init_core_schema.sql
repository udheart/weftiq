-- Weftiq Community Edition: Core Schema (MySQL 8.0)

CREATE TABLE agents (
    id                   BIGINT       NOT NULL COMMENT '坐席 ID (Snowflake ASSIGN_ID)',
    username             VARCHAR(64)  NOT NULL COMMENT '登录账号',
    email                VARCHAR(128) NULL     COMMENT '邮箱（可选）',
    password_hash        VARCHAR(255) NULL     COMMENT 'BCrypt 密码哈希（SSO 场景可为空）',
    display_name         VARCHAR(64)  NOT NULL COMMENT '坐席对外展示昵称',
    avatar_url           VARCHAR(512) NULL     COMMENT '头像 URL',
    role                 VARCHAR(32)  NOT NULL DEFAULT 'agent' COMMENT '角色: admin / agent',
    online_status        VARCHAR(16)  NOT NULL DEFAULT 'offline' COMMENT '接待状态: online / busy / offline',
    max_concurrent_chats INT          NOT NULL DEFAULT 10 COMMENT '最大并发接待上限',
    enabled              TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用: 1 启用 / 0 停用',
    created_at           DATETIME(3)  NOT NULL COMMENT '创建时间',
    updated_at           DATETIME(3)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agents_username (username),
    UNIQUE KEY uk_agents_email (email),
    KEY idx_agents_status_enabled (online_status, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='坐席账号表';

CREATE TABLE channels (
    id           BIGINT       NOT NULL COMMENT '渠道实例 ID',
    channel_type VARCHAR(32)  NOT NULL COMMENT '渠道类型: web_widget / webhook / wechat_mp / wecom_kf / wechat_miniapp / douyin / xiaohongshu',
    channel_key  VARCHAR(64)  NOT NULL COMMENT '对外公开标识（Widget 嵌入键或 Webhook 路径标识）',
    name         VARCHAR(100) NOT NULL COMMENT '渠道展示名称',
    ai_mode      VARCHAR(16)  NOT NULL DEFAULT 'copilot' COMMENT 'AI 协同模式: off / copilot / auto_reply',
    config       JSON         NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '渠道配置与凭据引用',
    enabled      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用: 1 启用 / 0 停用',
    created_at   DATETIME(3)  NOT NULL COMMENT '创建时间',
    updated_at   DATETIME(3)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_channels_key (channel_key),
    KEY idx_channels_type_enabled (channel_type, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='全渠道账号配置表';

CREATE TABLE visitors (
    id           BIGINT       NOT NULL COMMENT '访客统一主档 ID',
    display_name VARCHAR(100) NULL     COMMENT '访客昵称',
    email        VARCHAR(128) NULL     COMMENT '邮箱',
    phone        VARCHAR(32)  NULL     COMMENT '手机号',
    avatar_url   VARCHAR(512) NULL     COMMENT '头像 URL',
    attributes   JSON         NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '扩展属性（来源页、设备、标签、客户备注等）',
    last_seen_at DATETIME(3)  NULL     COMMENT '最近活跃时间',
    created_at   DATETIME(3)  NOT NULL COMMENT '创建时间',
    updated_at   DATETIME(3)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_visitors_phone (phone),
    KEY idx_visitors_email (email),
    KEY idx_visitors_last_seen (last_seen_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一访客与客户档案表';

CREATE TABLE visitor_identities (
    id           BIGINT       NOT NULL COMMENT '身份映射记录 ID',
    visitor_id   BIGINT       NOT NULL COMMENT '关联 visitors.id',
    channel_id   BIGINT       NOT NULL COMMENT '关联 channels.id',
    external_uid VARCHAR(128) NOT NULL COMMENT '渠道侧访客唯一 ID（Web Token / OpenID / external_userid 等）',
    meta         JSON         NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '渠道侧附加元数据（如 unionid、来源场景等）',
    created_at   DATETIME(3)  NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_visitor_identities_channel_uid (channel_id, external_uid),
    KEY idx_visitor_identities_visitor (visitor_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='全渠道外部访客身份映射表';

CREATE TABLE conversations (
    id                       BIGINT       NOT NULL COMMENT '会话 ID',
    channel_id               BIGINT       NOT NULL COMMENT '来源渠道 channels.id',
    visitor_id               BIGINT       NOT NULL COMMENT '访客 visitors.id',
    assignee_agent_id        BIGINT       NULL     COMMENT '当前接待坐席 agents.id',
    external_conversation_id VARCHAR(128) NULL     COMMENT '外部平台会话 ID',
    status                   VARCHAR(16)  NOT NULL DEFAULT 'open' COMMENT '会话状态: bot / queued / open / resolved / closed',
    handling_mode            VARCHAR(16)  NOT NULL DEFAULT 'human' COMMENT '协同模式: ai / human / hybrid',
    priority                 SMALLINT     NOT NULL DEFAULT 0 COMMENT '会话优先级',
    subject                  VARCHAR(200) NULL     COMMENT '会话主题或 AI 摘要',
    tags                     JSON         NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '会话标签数组',
    last_seq                 BIGINT       NOT NULL DEFAULT 0 COMMENT '会话当前最大消息序号',
    last_message_id          BIGINT       NULL     COMMENT '最新可见消息 ID',
    last_message_preview     VARCHAR(200) NULL     COMMENT '列表展示用的最新消息预览',
    last_message_at          DATETIME(3)  NULL     COMMENT '最新消息时间',
    reply_deadline_at        DATETIME(3)  NULL     COMMENT '平台回复窗口截止时间（WS 渠道为 NULL 不限）',
    reply_quota_remaining    INT          NULL     COMMENT '平台剩余主动回复条数（不限渠道为 NULL）',
    unread_agent_count       INT          NOT NULL DEFAULT 0 COMMENT '坐席侧未读数',
    unread_visitor_count     INT          NOT NULL DEFAULT 0 COMMENT '访客侧未读数',
    first_response_at        DATETIME(3)  NULL     COMMENT '首次人工响应时间',
    resolved_at              DATETIME(3)  NULL     COMMENT '解决时间',
    created_at               DATETIME(3)  NOT NULL COMMENT '创建时间',
    updated_at               DATETIME(3)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_conv_agent_status_last (assignee_agent_id, status, last_message_at DESC),
    KEY idx_conv_status_last (status, last_message_at DESC),
    KEY idx_conv_channel_ext (channel_id, external_conversation_id),
    KEY idx_conv_visitor_created (visitor_id, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会话主表';

CREATE TABLE messages (
    id              BIGINT       NOT NULL COMMENT '消息全局 ID',
    conversation_id BIGINT       NOT NULL COMMENT '所属会话 conversations.id',
    seq             BIGINT       NOT NULL COMMENT '会话内严格单调递增序号',
    client_msg_id   VARCHAR(64)  NULL     COMMENT '客户端幂等去重键',
    external_msg_id VARCHAR(128) NULL     COMMENT '第三方平台消息 ID（入站防重 / 出站回执）',
    sender_type     VARCHAR(16)  NOT NULL COMMENT '发送方: visitor / agent / ai / system',
    sender_id       BIGINT       NULL     COMMENT '发送方 ID（访客或坐席 ID）',
    visibility      VARCHAR(16)  NOT NULL DEFAULT 'public' COMMENT '可见性: public / internal',
    msg_type        VARCHAR(24)  NOT NULL DEFAULT 'text' COMMENT '消息类型: text / image / file / video / card / event',
    content         TEXT         NULL     COMMENT '纯文本或 Markdown 内容',
    payload         JSON         NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '结构化扩展载荷',
    delivery_status VARCHAR(16)  NOT NULL DEFAULT 'sent' COMMENT '投递状态: pending / sent / failed',
    failure_reason  VARCHAR(255) NULL     COMMENT '投递失败原因',
    created_at      DATETIME(3)  NOT NULL COMMENT '服务端落库时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_msg_conv_seq (conversation_id, seq),
    UNIQUE KEY uk_msg_conv_client_id (conversation_id, client_msg_id),
    UNIQUE KEY uk_msg_conv_ext_id (conversation_id, external_msg_id),
    KEY idx_msg_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会话消息表';

CREATE TABLE ai_interactions (
    id                 BIGINT       NOT NULL COMMENT 'AI 交互记录 ID',
    conversation_id    BIGINT       NOT NULL COMMENT '所属会话 conversations.id',
    trigger_message_id BIGINT       NULL     COMMENT '触发本次推理的访客消息 ID',
    reply_message_id   BIGINT       NULL     COMMENT '实际发出的回复消息 ID',
    agent_id           BIGINT       NULL     COMMENT '关联坐席 ID（辅助推荐场景）',
    mode               VARCHAR(24)  NOT NULL COMMENT '协同模式: auto_reply / copilot_suggest / summary',
    provider_id        VARCHAR(64)  NOT NULL COMMENT 'AI 提供商 ID',
    model_name         VARCHAR(64)  NOT NULL COMMENT '调用模型名称',
    input_text         TEXT         NULL     COMMENT '输入问题摘要',
    output_text        TEXT         NULL     COMMENT 'AI 生成结果或推荐文案',
    citations          JSON         NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '知识库引用溯源片段列表',
    confidence         DECIMAL(4,3) NULL     COMMENT '置信度分值 (0.000 ~ 1.000)',
    adoption_status    VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT '采纳状态: pending / adopted / edited / rejected / sent_auto',
    handoff_triggered  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否触发转人工: 1 是 / 0 否',
    handoff_reason     VARCHAR(64)  NULL     COMMENT '转人工原因',
    prompt_tokens      INT          NOT NULL DEFAULT 0 COMMENT '输入 Token 数',
    completion_tokens  INT          NOT NULL DEFAULT 0 COMMENT '输出 Token 数',
    latency_ms         INT          NOT NULL DEFAULT 0 COMMENT '响应耗时（毫秒）',
    status             VARCHAR(16)  NOT NULL DEFAULT 'success' COMMENT '执行状态: success / failed / timeout',
    error_message      VARCHAR(512) NULL     COMMENT '异常原因',
    created_at         DATETIME(3)  NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_ai_conv_created (conversation_id, created_at DESC),
    KEY idx_ai_mode_created (mode, created_at DESC),
    KEY idx_ai_adoption_created (adoption_status, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI 问答与人机协同记录表';
