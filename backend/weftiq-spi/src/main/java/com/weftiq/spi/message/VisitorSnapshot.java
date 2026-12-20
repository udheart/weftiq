package com.weftiq.spi.message;

import java.util.Map;

/**
 * 渠道适配器提取的访客资料快照。
 */
public record VisitorSnapshot(
        String displayName,
        String avatarUrl,
        String phone,
        String email,
        Map<String, Object> attributes
) {
}
