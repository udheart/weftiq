package com.weftiq.spi.auth;

import java.time.Instant;

/**
 * 认证通过后的坐席身份快照（供业务层与扩展插件读取）。
 */
public record AuthenticatedAgent(
        Long agentId,
        String username,
        String role,
        Instant expiresAt
) {
    public boolean isAdmin() {
        return "admin".equals(role);
    }
}
