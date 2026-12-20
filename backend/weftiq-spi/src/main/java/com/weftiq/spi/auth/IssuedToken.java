package com.weftiq.spi.auth;

import java.time.Instant;

/**
 * 认证令牌签发结果。
 */
public record IssuedToken(String token, Instant expiresAt) {
}
