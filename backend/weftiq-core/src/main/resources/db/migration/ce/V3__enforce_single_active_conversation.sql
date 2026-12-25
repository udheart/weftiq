-- Weftiq Community Edition: 强制同一渠道同一访客最多存在一条活跃会话

-- 1. 升级前存量数据自愈：若同一 (channel_id, visitor_id) 存在多条活跃会话，仅保留最新一条，其余旧记录收敛为 closed
UPDATE conversations c
JOIN (
    SELECT c1.id
    FROM conversations c1
    JOIN conversations c2
      ON c1.channel_id = c2.channel_id
     AND c1.visitor_id = c2.visitor_id
     AND c1.status IN ('bot', 'queued', 'open')
     AND c2.status IN ('bot', 'queued', 'open')
     AND (c1.created_at < c2.created_at OR (c1.created_at = c2.created_at AND c1.id < c2.id))
) dup ON c.id = dup.id
SET c.status = 'closed';

-- 2. 新增虚拟生成列与活跃态唯一索引（活跃为 1 严格唯一，resolved/closed 为 NULL 允许无限保留历史会话）
ALTER TABLE conversations
    ADD COLUMN active_flag TINYINT GENERATED ALWAYS AS (
        CASE WHEN status IN ('bot', 'queued', 'open') THEN 1 ELSE NULL END
    ) VIRTUAL COMMENT '活跃态唯一约束辅助列：活跃态为 1，终态为 NULL',
    ADD UNIQUE KEY uk_conv_channel_visitor_active (channel_id, visitor_id, active_flag);
