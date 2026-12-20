package com.weftiq.core.auth;

import com.weftiq.core.agent.AgentService;
import com.weftiq.core.agent.AgentService.CreateAgentCommand;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.spi.auth.AuthTokenService;
import com.weftiq.spi.auth.AuthenticatedAgent;
import com.weftiq.spi.auth.IssuedToken;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 坐席认证、首次管理员初始化与会话校验服务。
 */
public class AuthService {

    private final Object setupLock = new Object();

    private final AgentService agentService;
    private final AgentMapper agentMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthTokenService authTokenService;
    private final TransactionTemplate transactionTemplate;

    public AuthService(
            AgentService agentService,
            AgentMapper agentMapper,
            PasswordEncoder passwordEncoder,
            AuthTokenService authTokenService,
            TransactionTemplate transactionTemplate
    ) {
        this.agentService = agentService;
        this.agentMapper = agentMapper;
        this.passwordEncoder = passwordEncoder;
        this.authTokenService = authTokenService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 判断系统是否已完成初始化（是否存在任意坐席账号）。
     */
    public boolean isInitialized() {
        return agentService.countAgents() > 0;
    }

    /**
     * 首次部署一次性初始化超级管理员账号并直接签发登录令牌。
     */
    public AuthSession setupInitialAdmin(SetupAdminCommand command) {
        synchronized (setupLock) {
            AgentEntity admin = transactionTemplate.execute(status -> {
                if (agentService.countAgents() > 0) {
                    throw new WeftiqException(ErrorCode.SYSTEM_ALREADY_INITIALIZED);
                }
                return agentService.createAgent(new CreateAgentCommand(
                        command.username(),
                        command.email(),
                        command.rawPassword(),
                        command.displayName(),
                        null,
                        "admin",
                        20
                ));
            });
            IssuedToken issued = authTokenService.issueToken(admin.getId(), admin.getUsername(), admin.getRole());
            return new AuthSession(issued.token(), issued.expiresAt(), admin);
        }
    }

    /**
     * 账号密码登录并签发令牌。
     */
    public AuthSession login(String username, String rawPassword) {
        AgentEntity agent = agentService.findByUsername(username)
                .orElseThrow(() -> new WeftiqException(ErrorCode.AUTH_INVALID_CREDENTIALS));

        if (agent.getPasswordHash() == null || !passwordEncoder.matches(rawPassword, agent.getPasswordHash())) {
            throw new WeftiqException(ErrorCode.AUTH_INVALID_CREDENTIALS);
        }
        if (!Boolean.TRUE.equals(agent.getEnabled())) {
            throw new WeftiqException(ErrorCode.AGENT_DISABLED);
        }

        IssuedToken issued = authTokenService.issueToken(agent.getId(), agent.getUsername(), agent.getRole());
        return new AuthSession(issued.token(), issued.expiresAt(), agent);
    }

    /**
     * 校验令牌并回查数据库最新账号状态，确保停用账号立即失效。
     */
    public AgentEntity authenticateToken(String rawToken) {
        AuthenticatedAgent claims = authTokenService.parseToken(rawToken)
                .orElseThrow(() -> new WeftiqException(ErrorCode.UNAUTHORIZED));

        AgentEntity agent = agentMapper.selectById(claims.agentId());
        if (agent == null) {
            throw new WeftiqException(ErrorCode.UNAUTHORIZED);
        }
        if (!Boolean.TRUE.equals(agent.getEnabled())) {
            throw new WeftiqException(ErrorCode.AGENT_DISABLED);
        }
        return agent;
    }

    /**
     * 退出登录并将坐席接待状态置为离线。
     */
    public void logout(Long agentId) {
        agentService.updateOnlineStatus(agentId, "offline");
    }

    /**
     * 修改当前已登录坐席密码。
     */
    public void changeOwnPassword(Long agentId, String currentPassword, String newPassword) {
        agentService.changeOwnPassword(agentId, currentPassword, newPassword);
    }

    public record SetupAdminCommand(
            String username,
            String email,
            String rawPassword,
            String displayName
    ) {
    }

    public record AuthSession(
            String token,
            Instant expiresAt,
            AgentEntity agent
    ) {
    }
}
