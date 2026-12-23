package com.weftiq.web.autoconfigure;

import com.weftiq.core.autoconfigure.WeftiqCoreAutoConfiguration;
import com.weftiq.core.autoconfigure.WeftiqPersistenceAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * 社区版 Web API、鉴权拦截与原生 WebSocket 网关自动装配入口。
 * 显式声明在核心自动装配之前加载，确保 WebSocketSessionRegistry 优先注册为 RealtimeEventPublisher 实现。
 */
@AutoConfiguration(before = {WeftiqCoreAutoConfiguration.class, WeftiqPersistenceAutoConfiguration.class})
@ComponentScan(basePackages = "com.weftiq.web")
public class WeftiqWebAutoConfiguration {
}
