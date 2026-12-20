package com.weftiq.server.api;

import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.VisitorEntity;
import com.weftiq.core.persistence.entity.VisitorIdentityEntity;
import com.weftiq.core.visitor.VisitorService;
import com.weftiq.core.visitor.VisitorService.UpdateVisitorCommand;
import com.weftiq.core.visitor.VisitorService.VisitorProfile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访客客户档案详情、资料编辑与历史会话回溯接口。
 */
@RestController
@RequestMapping("/api/v1/visitors")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class VisitorController {

    private final VisitorService visitorService;

    public VisitorController(VisitorService visitorService) {
        this.visitorService = visitorService;
    }

    @GetMapping("/{id}")
    public VisitorProfileView getVisitorProfile(
            @PathVariable("id") Long id,
            @RequestParam(name = "historyLimit", defaultValue = "20") int historyLimit
    ) {
        return VisitorProfileView.from(visitorService.getVisitorProfile(id, historyLimit));
    }

    @PatchMapping("/{id}")
    public VisitorProfileView updateVisitorProfile(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateVisitorRequest request
    ) {
        visitorService.updateVisitorProfile(id, new UpdateVisitorCommand(
                request.displayName(),
                request.phone(),
                request.email(),
                request.attributes()
        ));
        return VisitorProfileView.from(visitorService.getVisitorProfile(id, 20));
    }

    public record UpdateVisitorRequest(
            @Size(max = 100) String displayName,
            @Size(max = 32) String phone,
            @Size(max = 128) String email,
            Map<String, Object> attributes
    ) {
    }

    public record VisitorIdentityView(
            String channelId,
            String channelType,
            String channelName,
            String externalUid
    ) {
    }

    public record VisitorConversationHistoryItem(
            String id,
            String channelId,
            String channelType,
            String channelName,
            String status,
            Long lastSeq,
            String lastMessagePreview,
            LocalDateTime lastMessageAt,
            LocalDateTime createdAt
    ) {
    }

    public record VisitorProfileView(
            String id,
            String displayName,
            String phone,
            String email,
            String avatarUrl,
            Map<String, Object> attributes,
            LocalDateTime lastSeenAt,
            LocalDateTime createdAt,
            List<VisitorIdentityView> identities,
            List<VisitorConversationHistoryItem> conversations
    ) {
        public static VisitorProfileView from(VisitorProfile profile) {
            VisitorEntity visitor = profile.visitor();
            Map<Long, ChannelEntity> channelMap = profile.channelMap();

            List<VisitorIdentityView> identityViews = profile.identities().stream()
                    .map(item -> {
                        ChannelEntity ch = channelMap.get(item.getChannelId());
                        return new VisitorIdentityView(
                                String.valueOf(item.getChannelId()),
                                ch != null ? ch.getChannelType() : null,
                                ch != null ? ch.getName() : null,
                                item.getExternalUid()
                        );
                    })
                    .toList();

            List<VisitorConversationHistoryItem> historyViews = profile.conversations().stream()
                    .map(conv -> {
                        ChannelEntity ch = channelMap.get(conv.getChannelId());
                        return new VisitorConversationHistoryItem(
                                String.valueOf(conv.getId()),
                                String.valueOf(conv.getChannelId()),
                                ch != null ? ch.getChannelType() : null,
                                ch != null ? ch.getName() : null,
                                conv.getStatus(),
                                conv.getLastSeq(),
                                conv.getLastMessagePreview(),
                                conv.getLastMessageAt(),
                                conv.getCreatedAt()
                        );
                    })
                    .toList();

            return new VisitorProfileView(
                    String.valueOf(visitor.getId()),
                    visitor.getDisplayName(),
                    visitor.getPhone(),
                    visitor.getEmail(),
                    visitor.getAvatarUrl(),
                    visitor.getAttributes() != null ? visitor.getAttributes() : Map.of(),
                    visitor.getLastSeenAt(),
                    visitor.getCreatedAt(),
                    identityViews,
                    historyViews
            );
        }
    }
}
