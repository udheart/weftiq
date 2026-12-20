package com.weftiq.core.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;

public class AgentService {

    private static final Set<String> ALLOWED_ROLES = Set.of("admin", "agent");
    private static final Set<String> ALLOWED_ONLINE_STATUSES = Set.of("online", "busy", "offline");

    private final AgentMapper agentMapper;
    private final PasswordEncoder passwordEncoder;

    public AgentService(AgentMapper agentMapper, PasswordEncoder passwordEncoder) {
        this.agentMapper = agentMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public long countAgents() {
        Long count = agentMapper.selectCount(null);
        return count != null ? count : 0L;
    }

    public Optional<AgentEntity> findByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        AgentEntity agent = agentMapper.selectOne(
                new LambdaQueryWrapper<AgentEntity>().eq(AgentEntity::getUsername, username.trim())
        );
        return Optional.ofNullable(agent);
    }

    public List<AgentEntity> listAgents() {
        return agentMapper.selectList(
                new LambdaQueryWrapper<AgentEntity>().orderByDesc(AgentEntity::getCreatedAt)
        );
    }

    public AgentEntity getById(Long id) {
        AgentEntity agent = agentMapper.selectById(id);
        if (agent == null) {
            throw new WeftiqException(ErrorCode.AGENT_NOT_FOUND, "坐席账号不存在: " + id);
        }
        return agent;
    }

    public AgentEntity createAgent(CreateAgentCommand command) {
        String username = command.username().trim();
        String email = normalizeBlankToNull(command.email());
        String role = command.role() == null || command.role().isBlank() ? "agent" : command.role().trim();
        if (!ALLOWED_ROLES.contains(role)) {
            throw new WeftiqException(ErrorCode.AGENT_INVALID_ROLE, "不支持的坐席角色: " + role);
        }

        Long usernameCount = agentMapper.selectCount(
                new LambdaQueryWrapper<AgentEntity>().eq(AgentEntity::getUsername, username)
        );
        if (usernameCount != null && usernameCount > 0) {
            throw new WeftiqException(ErrorCode.AGENT_USERNAME_EXISTS, "坐席登录账号已存在: " + username);
        }

        if (email != null) {
            Long emailCount = agentMapper.selectCount(
                    new LambdaQueryWrapper<AgentEntity>().eq(AgentEntity::getEmail, email)
            );
            if (emailCount != null && emailCount > 0) {
                throw new WeftiqException(ErrorCode.AGENT_EMAIL_EXISTS, "坐席邮箱已被占用: " + email);
            }
        }

        AgentEntity entity = new AgentEntity();
        entity.setUsername(username);
        entity.setEmail(email);
        entity.setPasswordHash(passwordEncoder.encode(command.rawPassword()));
        entity.setDisplayName(command.displayName().trim());
        entity.setAvatarUrl(normalizeBlankToNull(command.avatarUrl()));
        entity.setRole(role);
        entity.setOnlineStatus("offline");
        entity.setMaxConcurrentChats(command.maxConcurrentChats() != null ? command.maxConcurrentChats() : 10);
        entity.setEnabled(true);

        agentMapper.insert(entity);
        return entity;
    }

    public AgentEntity updateOnlineStatus(Long id, String onlineStatus) {
        String normalized = onlineStatus == null ? "" : onlineStatus.trim();
        if (!ALLOWED_ONLINE_STATUSES.contains(normalized)) {
            throw new WeftiqException(ErrorCode.AGENT_INVALID_STATUS, "不支持的坐席在线状态: " + onlineStatus);
        }

        AgentEntity existing = getById(id);
        existing.setOnlineStatus(normalized);
        agentMapper.updateById(existing);
        return existing;
    }

    public AgentEntity updateEnabled(Long id, boolean enabled) {
        AgentEntity existing = getById(id);
        existing.setEnabled(enabled);
        if (!enabled) {
            existing.setOnlineStatus("offline");
        }
        agentMapper.updateById(existing);
        return existing;
    }

    /**
     * 坐席校验原密码后自行修改登录密码。
     */
    public void changeOwnPassword(Long agentId, String currentPassword, String newPassword) {
        AgentEntity existing = getById(agentId);
        if (existing.getPasswordHash() == null || !passwordEncoder.matches(currentPassword, existing.getPasswordHash())) {
            throw new WeftiqException(ErrorCode.AUTH_INVALID_CREDENTIALS, "当前密码不正确");
        }
        existing.setPasswordHash(passwordEncoder.encode(newPassword));
        agentMapper.updateById(existing);
    }

    /**
     * 管理员直接重置指定坐席的登录密码。
     */
    public void resetPassword(Long targetAgentId, String newPassword) {
        AgentEntity existing = getById(targetAgentId);
        existing.setPasswordHash(passwordEncoder.encode(newPassword));
        agentMapper.updateById(existing);
    }

    private static String normalizeBlankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public record CreateAgentCommand(
            String username,
            String email,
            String rawPassword,
            String displayName,
            String avatarUrl,
            String role,
            Integer maxConcurrentChats
    ) {
    }
}
