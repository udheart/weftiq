package com.weftiq.server.api;

import com.weftiq.core.ai.AiAssistantService;
import com.weftiq.core.ai.AiAssistantService.AiStatusInfo;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.persistence.entity.AiInteractionEntity;
import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.server.auth.AuthContext;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI 协同状态查询、坐席 Copilot SSE 逐字流式推荐回复及采纳回写接口。
 */
@RestController
@RequestMapping("/api/v1")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AiController {

    private static final long SSE_TIMEOUT_MS = 90_000L;

    private final AiAssistantService aiAssistantService;

    public AiController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @GetMapping("/ai/status")
    public AiStatusInfo status() {
        return aiAssistantService.getAiStatus();
    }

    @GetMapping("/conversations/{id}/ai/interactions")
    public List<AiInteractionView> listInteractions(
            @PathVariable("id") Long conversationId,
            @RequestParam(name = "limit", defaultValue = "10") int limit
    ) {
        return aiAssistantService.listInteractions(conversationId, limit).stream()
                .map(AiInteractionView::from)
                .toList();
    }

    @PostMapping(value = "/conversations/{id}/ai/suggest/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamSuggest(
            @PathVariable("id") Long conversationId,
            HttpServletResponse response
    ) {
        AgentEntity currentAgent = AuthContext.requireCurrentAgent();
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        AtomicBoolean disconnected = new AtomicBoolean(false);
        emitter.onCompletion(() -> disconnected.set(true));
        emitter.onTimeout(() -> disconnected.set(true));
        emitter.onError(ex -> disconnected.set(true));

        Long agentId = currentAgent.getId();
        aiAssistantService.submitAsync(() -> {
            try {
                AiInteractionEntity interaction = aiAssistantService.streamCopilotSuggest(
                        conversationId,
                        agentId,
                        delta -> {
                            if (disconnected.get()) {
                                return;
                            }
                            try {
                                emitter.send(SseEmitter.event()
                                        .name("delta")
                                        .data(Map.of("delta", delta), MediaType.APPLICATION_JSON));
                            } catch (IOException ex) {
                                disconnected.set(true);
                            }
                        }
                );
                if (!disconnected.get()) {
                    emitter.send(SseEmitter.event()
                            .name("done")
                            .data(AiInteractionView.from(interaction), MediaType.APPLICATION_JSON));
                }
                emitter.complete();
            } catch (WeftiqException ex) {
                sendSseErrorAndComplete(emitter, disconnected, ex.getCode(), ex.getMessage());
            } catch (Exception ex) {
                sendSseErrorAndComplete(emitter, disconnected, ErrorCode.AI_PROVIDER_ERROR.getCode(), "AI 推荐生成失败，请稍后重试");
            }
        });

        return emitter;
    }

    @PatchMapping("/ai/interactions/{id}/adoption")
    public AiInteractionView updateAdoption(
            @PathVariable("id") Long interactionId,
            @Valid @RequestBody UpdateAdoptionRequest request
    ) {
        AiInteractionEntity updated = aiAssistantService.updateAdoption(
                interactionId,
                request.adoptionStatus(),
                request.replyMessageId()
        );
        return AiInteractionView.from(updated);
    }

    private static void sendSseErrorAndComplete(
            SseEmitter emitter,
            AtomicBoolean disconnected,
            String code,
            String message
    ) {
        if (!disconnected.get()) {
            try {
                emitter.send(SseEmitter.event()
                        .name("error")
                        .data(Map.of("code", code, "message", message), MediaType.APPLICATION_JSON));
            } catch (IOException ignored) {
            }
        }
        emitter.complete();
    }

    public record UpdateAdoptionRequest(
            @NotBlank String adoptionStatus,
            Long replyMessageId
    ) {
    }

    public record AiInteractionView(
            String id,
            String conversationId,
            String triggerMessageId,
            String replyMessageId,
            String agentId,
            String mode,
            String providerId,
            String modelName,
            String inputText,
            String outputText,
            List<Map<String, Object>> citations,
            String adoptionStatus,
            Boolean handoffTriggered,
            String handoffReason,
            Integer promptTokens,
            Integer completionTokens,
            Integer latencyMs,
            String status,
            String errorMessage,
            LocalDateTime createdAt
    ) {
        public static AiInteractionView from(AiInteractionEntity entity) {
            return new AiInteractionView(
                    String.valueOf(entity.getId()),
                    String.valueOf(entity.getConversationId()),
                    entity.getTriggerMessageId() != null ? String.valueOf(entity.getTriggerMessageId()) : null,
                    entity.getReplyMessageId() != null ? String.valueOf(entity.getReplyMessageId()) : null,
                    entity.getAgentId() != null ? String.valueOf(entity.getAgentId()) : null,
                    entity.getMode(),
                    entity.getProviderId(),
                    entity.getModelName(),
                    entity.getInputText(),
                    entity.getOutputText(),
                    entity.getCitations() != null ? entity.getCitations() : List.of(),
                    entity.getAdoptionStatus(),
                    entity.getHandoffTriggered(),
                    entity.getHandoffReason(),
                    entity.getPromptTokens(),
                    entity.getCompletionTokens(),
                    entity.getLatencyMs(),
                    entity.getStatus(),
                    entity.getErrorMessage(),
                    entity.getCreatedAt()
            );
        }
    }
}
