package com.weftiq.server.auth;

import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;

/**
 * 当前 HTTP 请求线程的已认证坐席上下文。
 */
public final class AuthContext {

    private static final ThreadLocal<AgentEntity> CURRENT_AGENT = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void setCurrentAgent(AgentEntity agent) {
        CURRENT_AGENT.set(agent);
    }

    public static AgentEntity getCurrentAgent() {
        return CURRENT_AGENT.get();
    }

    public static AgentEntity requireCurrentAgent() {
        AgentEntity agent = CURRENT_AGENT.get();
        if (agent == null) {
            throw new WeftiqException(ErrorCode.UNAUTHORIZED);
        }
        return agent;
    }

    public static void clear() {
        CURRENT_AGENT.remove();
    }
}
