package com.weftiq.server.api;

import com.weftiq.core.auth.AuthService;
import com.weftiq.core.auth.AuthService.AuthSession;
import com.weftiq.core.auth.AuthService.SetupAdminCommand;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.server.api.AgentController.AgentView;
import com.weftiq.server.auth.AuthContext;
import com.weftiq.server.ws.WebSocketSessionRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 坐席认证与首次管理员初始化接口。
 */
@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AuthController {

    private final AuthService authService;
    private final WebSocketSessionRegistry sessionRegistry;

    public AuthController(AuthService authService, WebSocketSessionRegistry sessionRegistry) {
        this.authService = authService;
        this.sessionRegistry = sessionRegistry;
    }

    @GetMapping("/status")
    public AuthStatusView status() {
        return new AuthStatusView(authService.isInitialized());
    }

    @PostMapping("/setup")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthSessionView setup(@Valid @RequestBody SetupAdminRequest request) {
        AuthSession session = authService.setupInitialAdmin(new SetupAdminCommand(
                request.username(),
                request.email(),
                request.password(),
                request.displayName()
        ));
        return AuthSessionView.from(session);
    }

    @PostMapping("/login")
    public AuthSessionView login(@Valid @RequestBody LoginRequest request) {
        AuthSession session = authService.login(request.username(), request.password());
        return AuthSessionView.from(session);
    }

    @GetMapping("/me")
    public AgentView me() {
        return AgentView.from(AuthContext.requireCurrentAgent());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        AgentEntity current = AuthContext.requireCurrentAgent();
        authService.logout(current.getId());
        sessionRegistry.closeAgentSessions(current.getId());
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        AgentEntity current = AuthContext.requireCurrentAgent();
        authService.changeOwnPassword(current.getId(), request.currentPassword(), request.newPassword());
    }

    public record AuthStatusView(boolean initialized) {
    }

    public record SetupAdminRequest(
            @NotBlank @Size(max = 64) String username,
            @Email @Size(max = 128) String email,
            @NotBlank @Size(min = 6, max = 72) String password,
            @NotBlank @Size(max = 64) String displayName
    ) {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Size(max = 72) String password
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank @Size(min = 6, max = 72) String newPassword
    ) {
    }

    public record AuthSessionView(
            String token,
            Instant expiresAt,
            AgentView agent
    ) {
        public static AuthSessionView from(AuthSession session) {
            return new AuthSessionView(
                    session.token(),
                    session.expiresAt(),
                    AgentView.from(session.agent())
            );
        }
    }
}
