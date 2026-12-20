package com.weftiq.server.api;

import com.weftiq.core.channel.ChannelService;
import com.weftiq.core.channel.ChannelService.CreateChannelCommand;
import com.weftiq.core.channel.ChannelService.UpdateChannelCommand;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.server.auth.RequireRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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
@RequestMapping("/api/v1/channels")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ChannelController {

    private final ChannelService channelService;

    public ChannelController(ChannelService channelService) {
        this.channelService = channelService;
    }

    @GetMapping
    public List<ChannelView> listChannels() {
        return channelService.listChannels().stream().map(ChannelView::from).toList();
    }

    @PostMapping
    @RequireRole("admin")
    @ResponseStatus(HttpStatus.CREATED)
    public ChannelView createChannel(@Valid @RequestBody CreateChannelRequest request) {
        ChannelEntity created = channelService.createChannel(new CreateChannelCommand(
                request.channelType(),
                request.channelKey(),
                request.name(),
                request.aiMode(),
                request.config(),
                request.enabled()
        ));
        return ChannelView.from(created);
    }

    @PatchMapping("/{id}")
    @RequireRole("admin")
    public ChannelView updateChannel(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateChannelRequest request
    ) {
        ChannelEntity updated = channelService.updateChannel(id, new UpdateChannelCommand(
                request.name(),
                request.aiMode(),
                request.config(),
                request.enabled()
        ));
        return ChannelView.from(updated);
    }

    public record CreateChannelRequest(
            @NotBlank @Size(max = 32) String channelType,
            @NotBlank @Size(max = 64) String channelKey,
            @NotBlank @Size(max = 100) String name,
            @Size(max = 16) String aiMode,
            Map<String, Object> config,
            Boolean enabled
    ) {
    }

    public record UpdateChannelRequest(
            @Size(max = 100) String name,
            @Size(max = 16) String aiMode,
            Map<String, Object> config,
            Boolean enabled
    ) {
    }

    public record ChannelView(
            String id,
            String channelType,
            String channelKey,
            String name,
            String aiMode,
            Map<String, Object> config,
            Boolean enabled,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static ChannelView from(ChannelEntity entity) {
            return new ChannelView(
                    String.valueOf(entity.getId()),
                    entity.getChannelType(),
                    entity.getChannelKey(),
                    entity.getName(),
                    entity.getAiMode(),
                    entity.getConfig(),
                    entity.getEnabled(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt()
            );
        }
    }
}
