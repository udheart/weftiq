package com.weftiq.spi.auth;

import java.util.Optional;

/**
 * 坐席认证令牌签发与解析扩展点（企业版可替换为 SSO 或集中式会话令牌实现）。
 */
public interface AuthTokenService {

    IssuedToken issueToken(Long agentId, String username, String role);

    Optional<AuthenticatedAgent> parseToken(String token);
}
