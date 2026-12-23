package com.weftiq.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.agent.AgentService;
import com.weftiq.core.auth.AuthService;
import com.weftiq.core.auth.AuthService.AuthSession;
import com.weftiq.core.auth.AuthService.SetupAdminCommand;
import com.weftiq.core.auth.HmacJwtTokenService;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.spi.auth.AuthenticatedAgent;
import com.weftiq.spi.auth.IssuedToken;
import com.weftiq.spi.auth.PublicEndpointProvider;
import com.weftiq.web.api.GlobalExceptionHandler;
import com.weftiq.web.auth.AuthContext;
import com.weftiq.web.auth.AuthInterceptor;
import com.weftiq.web.auth.RequireRole;
import com.weftiq.web.auth.WeftiqWebMvcConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证、首次管理员初始化与角色拦截器单元测试。
 */
class AuthFlowTests {

    private static final String TEST_SECRET = "weftiq-unit-test-secret-key-2026";

    private ObjectMapper objectMapper;
    private PasswordEncoder passwordEncoder;
    private AgentMapper agentMapper;
    private AgentService agentService;
    private HmacJwtTokenService tokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        passwordEncoder = new BCryptPasswordEncoder();
        agentMapper = mock(AgentMapper.class);
        agentService = new AgentService(agentMapper, passwordEncoder);
        tokenService = new HmacJwtTokenService(TEST_SECRET, 24, objectMapper, Clock.systemUTC());
        TransactionTemplate txTemplate = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(null);
            }
        };
        authService = new AuthService(agentService, agentMapper, passwordEncoder, tokenService, txTemplate);
    }

    @Test
    void jwtTokenIssueParseTamperAndExpiry() {
        Instant baseTime = Instant.parse("2026-06-01T00:00:00Z");
        HmacJwtTokenService fixedService = new HmacJwtTokenService(
                TEST_SECRET, 1, objectMapper, Clock.fixed(baseTime, ZoneOffset.UTC)
        );
        IssuedToken issued = fixedService.issueToken(1001L, "admin", "admin");

        Optional<AuthenticatedAgent> parsed = fixedService.parseToken(issued.token());
        assertThat(parsed).isPresent();
        assertThat(parsed.get().agentId()).isEqualTo(1001L);
        assertThat(parsed.get().username()).isEqualTo("admin");
        assertThat(parsed.get().isAdmin()).isTrue();

        // 篡改签名段必须验签失败
        String tampered = issued.token().substring(0, issued.token().length() - 2) + "xx";
        assertThat(fixedService.parseToken(tampered)).isEmpty();

        // 超过有效期必须拒绝
        HmacJwtTokenService expiredClockService = new HmacJwtTokenService(
                TEST_SECRET, 1, objectMapper, Clock.fixed(baseTime.plusSeconds(3601), ZoneOffset.UTC)
        );
        assertThat(expiredClockService.parseToken(issued.token())).isEmpty();
    }

    @Test
    void setupInitialAdminSucceedsOnceAndRejectsRepeat() {
        when(agentMapper.selectCount(any())).thenReturn(0L);
        when(agentMapper.insert(any(AgentEntity.class))).thenAnswer(inv -> {
            AgentEntity entity = inv.getArgument(0);
            entity.setId(5001L);
            return 1;
        });

        AuthSession session = authService.setupInitialAdmin(
                new SetupAdminCommand("root_admin", "admin@example.com", "Admin@1234", "超级管理员")
        );

        assertThat(session.token()).isNotBlank();
        assertThat(session.agent().getRole()).isEqualTo("admin");
        assertThat(session.agent().getUsername()).isEqualTo("root_admin");

        // 已有坐席后再次调用必须返回 409
        when(agentMapper.selectCount(null)).thenReturn(1L);
        assertThatThrownBy(() -> authService.setupInitialAdmin(
                new SetupAdminCommand("another", null, "Admin@1234", "重复初始化")
        ))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> {
                    WeftiqException we = (WeftiqException) ex;
                    assertThat(we.getCode()).isEqualTo(ErrorCode.SYSTEM_ALREADY_INITIALIZED.getCode());
                    assertThat(we.getHttpStatus()).isEqualTo(409);
                });
    }

    @Test
    void loginAndDisabledTokenImmediateRevocation() {
        AgentEntity agent = new AgentEntity();
        agent.setId(6001L);
        agent.setUsername("alice");
        agent.setDisplayName("客服小爱");
        agent.setPasswordHash(passwordEncoder.encode("Secret123"));
        agent.setRole("agent");
        agent.setEnabled(true);

        when(agentMapper.selectOne(any())).thenReturn(agent);
        when(agentMapper.selectById(6001L)).thenReturn(agent);

        AuthSession session = authService.login("alice", "Secret123");
        assertThat(authService.authenticateToken(session.token()).getId()).isEqualTo(6001L);

        // 密码错误返回 401
        assertThatThrownBy(() -> authService.login("alice", "WrongPass"))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> assertThat(((WeftiqException) ex).getHttpStatus()).isEqualTo(401));

        // 管理员停用坐席后，旧令牌立即失效返回 403
        agent.setEnabled(false);
        assertThatThrownBy(() -> authService.authenticateToken(session.token()))
                .isInstanceOf(WeftiqException.class)
                .satisfies(ex -> {
                    WeftiqException we = (WeftiqException) ex;
                    assertThat(we.getCode()).isEqualTo(ErrorCode.AGENT_DISABLED.getCode());
                    assertThat(we.getHttpStatus()).isEqualTo(403);
                });
    }

    @Test
    void interceptorEnforcesBearerAuthAndAdminRole() throws Exception {
        AgentEntity admin = new AgentEntity();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setRole("admin");
        admin.setEnabled(true);

        AgentEntity normalAgent = new AgentEntity();
        normalAgent.setId(2L);
        normalAgent.setUsername("kefu");
        normalAgent.setRole("agent");
        normalAgent.setEnabled(true);

        when(agentMapper.selectById(1L)).thenReturn(admin);
        when(agentMapper.selectById(2L)).thenReturn(normalAgent);

        String adminToken = tokenService.issueToken(1L, "admin", "admin").token();
        String agentToken = tokenService.issueToken(2L, "kefu", "agent").token();

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ProtectedTestController())
                .addInterceptors(new AuthInterceptor(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        // 无 Token 返回 401
        mockMvc.perform(get("/protected/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        // 普通坐席访问登录接口返回 200
        mockMvc.perform(get("/protected/me").header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("kefu"));

        // 普通坐席访问管理员接口返回 403
        mockMvc.perform(post("/protected/admin-only").header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // 管理员访问管理员接口返回 200
        mockMvc.perform(post("/protected/admin-only").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("admin-ok"));

        // 请求结束后 ThreadLocal 上下文已清理
        assertThat(AuthContext.getCurrentAgent()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void webMvcConfigMergesExtensionPublicEndpointProviders() {
        ObjectProvider<PublicEndpointProvider> providers = mock(ObjectProvider.class);
        when(providers.orderedStream()).thenReturn(Stream.of(
                () -> List.of("/api/v1/callbacks/wechat/**", "  ", "/api/v1/auth/login"),
                () -> List.of("/api/v1/callbacks/douyin/**")
        ));

        WeftiqWebMvcConfig config = new WeftiqWebMvcConfig(new AuthInterceptor(authService), providers);
        List<String> resolved = config.resolvePublicPaths();

        assertThat(resolved)
                .contains("/api/v1/system/info", "/api/v1/webhooks/**", "/api/v1/callbacks/wechat/**", "/api/v1/callbacks/douyin/**")
                .doesNotContain("  ")
                .doesNotHaveDuplicates();
    }

    @RestController
    static class ProtectedTestController {

        @GetMapping("/protected/me")
        String me() {
            return AuthContext.requireCurrentAgent().getUsername();
        }

        @PostMapping("/protected/admin-only")
        @RequireRole("admin")
        String adminOnly() {
            return "admin-ok";
        }
    }
}
