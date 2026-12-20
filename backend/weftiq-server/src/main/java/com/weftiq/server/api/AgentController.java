package com.weftiq.server.api;

import com.weftiq.core.agent.AgentService;
import com.weftiq.core.agent.AgentService.CreateAgentCommand;
import com.weftiq.core.persistence.entity.AgentEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agents")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @GetMapping
    public List<AgentView> listAgents() {
        return agentService.listAgents().stream().map(AgentView::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AgentView createAgent(@Valid @RequestBody CreateAgentRequest request) {
        AgentEntity created = agentService.createAgent(new CreateAgentCommand(
                request.username(),
                request.email(),
                request.password(),
                request.displayName(),
                request.avatarUrl(),
                request.role(),
                request.maxConcurrentChats()
        ));
        return AgentView.from(created);
    }

    @PatchMapping("/{id}/status")
    public AgentView updateOnlineStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateAgentStatusRequest request
    ) {
        return AgentView.from(agentService.updateOnlineStatus(id, request.onlineStatus()));
    }

    public record CreateAgentRequest(
            @NotBlank @Size(max = 64) String username,
            @Email @Size(max = 128) String email,
            @NotBlank @Size(min = 6, max = 72) String password,
            @NotBlank @Size(max = 64) String displayName,
            @Size(max = 512) String avatarUrl,
            @Size(max = 32) String role,
            @Min(1) @Max(500) Integer maxConcurrentChats
    ) {
    }

    public record UpdateAgentStatusRequest(
            @NotBlank String onlineStatus
    ) {
    }

    public record AgentView(
            String id,
            String username,
            String email,
            String displayName,
            String avatarUrl,
            String role,
            String onlineStatus,
            Integer maxConcurrentChats,
            Boolean enabled,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static AgentView from(AgentEntity entity) {
            return new AgentView(
                    String.valueOf(entity.getId()),
                    entity.getUsername(),
                    entity.getEmail(),
                    entity.getDisplayName(),
                    entity.getAvatarUrl(),
                    entity.getRole(),
                    entity.getOnlineStatus(),
                    entity.getMaxConcurrentChats(),
                    entity.getEnabled(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt()
            );
        }
    }
}
