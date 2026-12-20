package com.weftiq.server.api;

import com.weftiq.core.channel.ChannelService;
import com.weftiq.core.conversation.ConversationService;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.RealtimeEventPayloads;
import com.weftiq.core.messaging.RealtimeEventPayloads.MessageEventPayload;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.spi.storage.MediaStorageProvider;
import com.weftiq.spi.storage.StoredMedia;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 网站访客端浮窗配置拉取、会话初始化与断线消息补拉接口。
 */
@RestController
@CrossOrigin(originPatterns = "*")
@RequestMapping("/api/v1/widget")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WidgetController {

    private static final String DEFAULT_WELCOME = "您好，欢迎咨询织脉客服，请问有什么可以帮您？";

    private final ConversationService conversationService;
    private final ChannelService channelService;
    private final MediaStorageProvider storageProvider;

    public WidgetController(
            ConversationService conversationService,
            ChannelService channelService,
            MediaStorageProvider storageProvider
    ) {
        this.conversationService = conversationService;
        this.channelService = channelService;
        this.storageProvider = storageProvider;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public StoredMedia uploadMedia(
            @RequestParam("channelKey") String channelKey,
            @RequestParam("file") MultipartFile file
    ) {
        ChannelEntity channel = channelService.findByChannelKey(channelKey.trim())
                .orElseThrow(() -> new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND, "渠道标识不存在: " + channelKey));
        if (!Boolean.TRUE.equals(channel.getEnabled())) {
            throw new WeftiqException(ErrorCode.CHANNEL_DISABLED);
        }
        if (file == null || file.isEmpty()) {
            throw new WeftiqException(ErrorCode.BAD_REQUEST, "请选择要上传的文件");
        }
        try (InputStream in = file.getInputStream()) {
            return storageProvider.store(
                    file.getOriginalFilename(),
                    file.getContentType(),
                    in,
                    file.getSize()
            );
        } catch (IOException ex) {
            throw new IllegalStateException("读取访客上传文件失败", ex);
        }
    }

    @GetMapping("/config")
    public WidgetConfigView getWidgetConfig(@RequestParam("channelKey") String channelKey) {
        ChannelEntity channel = channelService.findByChannelKey(channelKey.trim())
                .orElseThrow(() -> new WeftiqException(ErrorCode.CHANNEL_NOT_FOUND, "渠道标识不存在: " + channelKey));
        Map<String, Object> cfg = channel.getConfig();
        Object rawWelcome = cfg != null ? cfg.get("welcome") : null;
        String welcome = rawWelcome instanceof String s && !s.isBlank() ? s.trim() : DEFAULT_WELCOME;
        return new WidgetConfigView(
                channel.getChannelKey(),
                channel.getName(),
                welcome,
                Boolean.TRUE.equals(channel.getEnabled())
        );
    }

    @GetMapping("/conversations/active")
    public ActiveWidgetConversationView getActiveConversation(
            @RequestParam("channelKey") String channelKey,
            @RequestParam("visitorUid") String visitorUid,
            @RequestParam(name = "afterSeq", required = false) Long afterSeq,
            @RequestParam(name = "limit", defaultValue = "50") int limit
    ) {
        Optional<ConversationEntity> activeOpt = conversationService.findActiveConversationForVisitor(
                channelKey.trim(),
                visitorUid.trim()
        );
        if (activeOpt.isEmpty()) {
            return new ActiveWidgetConversationView(null, null, 0L, 0, List.of());
        }

        ConversationEntity conv = activeOpt.get();
        List<MessageEventPayload> messages = conversationService.listMessages(conv.getId(), afterSeq, limit).stream()
                .filter(msg -> "public".equals(msg.getVisibility()))
                .map(RealtimeEventPayloads::toMessagePayload)
                .toList();

        return new ActiveWidgetConversationView(
                String.valueOf(conv.getId()),
                conv.getStatus(),
                conv.getLastSeq(),
                conv.getUnreadAgentCount(),
                messages
        );
    }

    public record WidgetConfigView(
            String channelKey,
            String channelName,
            String welcome,
            boolean enabled
    ) {
    }

    public record ActiveWidgetConversationView(
            String conversationId,
            String status,
            Long lastSeq,
            Integer unreadAgentCount,
            List<MessageEventPayload> messages
    ) {
    }
}
