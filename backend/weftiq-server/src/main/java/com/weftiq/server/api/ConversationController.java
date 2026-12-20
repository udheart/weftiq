package com.weftiq.server.api;

import com.weftiq.core.conversation.ConversationService;
import com.weftiq.core.conversation.ConversationService.ConversationSummary;
import com.weftiq.core.messaging.OutboundMessageService;
import com.weftiq.core.messaging.OutboundMessageService.SendAgentMessageCommand;
import com.weftiq.core.messaging.RealtimeEventPayloads;
import com.weftiq.core.messaging.RealtimeEventPayloads.ConversationEventPayload;
import com.weftiq.core.messaging.RealtimeEventPayloads.MessageEventPayload;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.entity.VisitorEntity;
import com.weftiq.spi.message.MessageType;
import com.weftiq.spi.message.TextPayload;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 坐席工作台会话与消息管理接口。
 */
@RestController
@RequestMapping("/api/v1/conversations")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ConversationController {

    private final ConversationService conversationService;
    private final OutboundMessageService outboundMessageService;

    public ConversationController(
            ConversationService conversationService,
            OutboundMessageService outboundMessageService
    ) {
        this.conversationService = conversationService;
        this.outboundMessageService = outboundMessageService;
    }

    @GetMapping
    public List<ConversationItemView> listConversations(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "assigneeAgentId", required = false) Long assigneeAgentId,
            @RequestParam(name = "limit", defaultValue = "50") int limit
    ) {
        return conversationService.listConversations(status, assigneeAgentId, limit).stream()
                .map(ConversationItemView::from)
                .toList();
    }

    @PostMapping("/{id}/assign")
    public ConversationEventPayload assignAgent(
            @PathVariable("id") Long id,
            @Valid @RequestBody AssignConversationRequest request
    ) {
        ConversationEntity updated = conversationService.assignAgent(id, request.agentId());
        return RealtimeEventPayloads.toConversationPayload(updated);
    }

    @PostMapping("/{id}/read")
    public ConversationEventPayload markRead(@PathVariable("id") Long id) {
        ConversationEntity updated = conversationService.markReadByAgent(id);
        return RealtimeEventPayloads.toConversationPayload(updated);
    }

    @PostMapping("/{id}/resolve")
    public ConversationEventPayload resolve(@PathVariable("id") Long id) {
        ConversationEntity updated = conversationService.resolveConversation(id);
        return RealtimeEventPayloads.toConversationPayload(updated);
    }

    @GetMapping("/{id}/messages")
    public List<MessageEventPayload> listMessages(
            @PathVariable("id") Long id,
            @RequestParam(name = "afterSeq", required = false) Long afterSeq,
            @RequestParam(name = "limit", defaultValue = "50") int limit
    ) {
        return conversationService.listMessages(id, afterSeq, limit).stream()
                .map(RealtimeEventPayloads::toMessagePayload)
                .toList();
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageEventPayload sendAgentMessage(
            @PathVariable("id") Long id,
            @Valid @RequestBody SendAgentMessageRequest request
    ) {
        MessageEntity sent = outboundMessageService.sendFromAgent(new SendAgentMessageCommand(
                id,
                request.agentId(),
                request.clientMsgId(),
                MessageType.TEXT,
                request.content().trim(),
                new TextPayload(request.content().trim())
        ));
        return RealtimeEventPayloads.toMessagePayload(sent);
    }

    public record AssignConversationRequest(@NotNull Long agentId) {
    }

    public record SendAgentMessageRequest(
            @NotNull Long agentId,
            @Size(max = 64) String clientMsgId,
            @NotBlank @Size(max = 4000) String content
    ) {
    }

    public record ConversationItemView(
            String id,
            String channelId,
            String channelType,
            String channelName,
            String visitorId,
            String visitorName,
            String visitorAvatarUrl,
            String assigneeAgentId,
            String status,
            String handlingMode,
            Long lastSeq,
            String lastMessagePreview,
            LocalDateTime lastMessageAt,
            Integer unreadAgentCount,
            LocalDateTime replyDeadlineAt,
            Integer replyQuotaRemaining,
            LocalDateTime createdAt
    ) {
        public static ConversationItemView from(ConversationSummary summary) {
            ConversationEntity conv = summary.conversation();
            VisitorEntity visitor = summary.visitor();
            ChannelEntity channel = summary.channel();
            return new ConversationItemView(
                    String.valueOf(conv.getId()),
                    String.valueOf(conv.getChannelId()),
                    channel != null ? channel.getChannelType() : null,
                    channel != null ? channel.getName() : null,
                    String.valueOf(conv.getVisitorId()),
                    visitor != null ? visitor.getDisplayName() : null,
                    visitor != null ? visitor.getAvatarUrl() : null,
                    conv.getAssigneeAgentId() != null ? String.valueOf(conv.getAssigneeAgentId()) : null,
                    conv.getStatus(),
                    conv.getHandlingMode(),
                    conv.getLastSeq(),
                    conv.getLastMessagePreview(),
                    conv.getLastMessageAt(),
                    conv.getUnreadAgentCount(),
                    conv.getReplyDeadlineAt(),
                    conv.getReplyQuotaRemaining(),
                    conv.getCreatedAt()
            );
        }
    }
}
