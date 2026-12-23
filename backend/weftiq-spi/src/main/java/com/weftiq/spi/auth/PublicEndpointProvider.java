package com.weftiq.spi.auth;

import java.util.List;

/**
 * 公开 HTTP 接口白名单扩展契约。
 * 供扩展模块或企业版渠道插件声明免坐席 JWT 拦截的路径模式（如第三方平台回调与 SSO 入口）。
 */
public interface PublicEndpointProvider {

    /**
     * 返回需要放行的 Ant 风格路径模式列表（例如 {@code /api/v1/callbacks/wechat/**}）。
     */
    List<String> getPublicPathPatterns();
}
