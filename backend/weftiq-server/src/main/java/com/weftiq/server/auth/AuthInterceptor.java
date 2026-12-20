package com.weftiq.server.auth;

import com.weftiq.core.auth.AuthService;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

/**
 * 坐席管理端 REST 接口统一认证与角色鉴权拦截器（兼容异步 SSE 线程上下文清理）。
 */
@Component
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AuthInterceptor implements AsyncHandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;

    public AuthInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getDispatcherType() == DispatcherType.ASYNC
                || "OPTIONS".equalsIgnoreCase(request.getMethod())
                || !(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new WeftiqException(ErrorCode.UNAUTHORIZED);
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new WeftiqException(ErrorCode.UNAUTHORIZED);
        }

        AgentEntity currentAgent = authService.authenticateToken(token);

        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole != null) {
            boolean matched = Arrays.stream(requireRole.value())
                    .anyMatch(role -> role.equals(currentAgent.getRole()));
            if (!matched) {
                throw new WeftiqException(ErrorCode.FORBIDDEN);
            }
        }

        AuthContext.setCurrentAgent(currentAgent);
        return true;
    }

    @Override
    public void afterConcurrentHandlingStarted(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) {
        AuthContext.clear();
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception ex
    ) {
        AuthContext.clear();
    }
}
