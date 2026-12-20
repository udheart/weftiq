package com.weftiq.core.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.core.messaging.OutboundMessageService;
import com.weftiq.core.messaging.OutboundMessageService.SendAiMessageCommand;
import com.weftiq.core.messaging.RealtimeEventPayloads;
import com.weftiq.core.persistence.entity.AiInteractionEntity;
import com.weftiq.core.persistence.entity.ChannelEntity;
import com.weftiq.core.persistence.entity.ConversationEntity;
import com.weftiq.core.persistence.entity.MessageEntity;
import com.weftiq.core.persistence.mapper.AiInteractionMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ai.AiChatMessage;
import com.weftiq.spi.ai.AiGenerateRequest;
import com.weftiq.spi.ai.AiGenerateResult;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.routing.ConversationRoutingStrategy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI 协同问答与坐席 Copilot 副驾驶编排服务。
 * 负责坐席流式推荐回复、交互采纳回写、自动接待异步编排以及关键词/异常兜底转人工。
 */
public class AiAssistantService implements AiAutoReplyTrigger, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);
    private static final Set<String> ALLOWED_ADOPTION_STATUSES = Set.of("adopted", "edited", "rejected");
    private static final String COPILOT_INSTRUCTION =
            "请站在客服坐席视角，针对访客最新问题直接起草一条专业、礼貌、简洁的中文回复建议，不要输出任何额外说明或引号。";
    private static final String KEYWORD_HANDOFF_NOTICE =
            "检测到您需要人工协助，已为您转接人工客服，请稍候。";
    private static final String ERROR_HANDOFF_NOTICE =
            "当前智能助手暂时繁忙，已自动为您转接人工客服，请稍候。";

    private final List<AiCopilotProvider> providers;
    private final WeftiqProperties.Ai config;
    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final ChannelMapper channelMapper;
    private final AiInteractionMapper aiInteractionMapper;
    private final ConversationRoutingStrategy routingStrategy;
    private final OutboundMessageService outboundMessageService;
    private final RealtimeEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;
    private final ExecutorService executorService;

    public AiAssistantService(
            List<AiCopilotProvider> providers,
            WeftiqProperties properties,
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            ChannelMapper channelMapper,
            AiInteractionMapper aiInteractionMapper,
            ConversationRoutingStrategy routingStrategy,
            OutboundMessageService outboundMessageService,
            RealtimeEventPublisher eventPublisher,
            TransactionTemplate transactionTemplate
    ) {
        this.providers = providers != null ? providers : List.of();
        this.config = properties.getAi() != null ? properties.getAi() : new WeftiqProperties.Ai();
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.channelMapper = channelMapper;
        this.aiInteractionMapper = aiInteractionMapper;
        this.routingStrategy = routingStrategy;
        this.outboundMessageService = outboundMessageService;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
        AtomicInteger counter = new AtomicInteger(1);
        this.executorService = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "weftiq-ai-worker-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public boolean isAiAutoReplyEnabled() {
        return findActiveProvider().isPresent();
    }

    /**
     * 查询当前 AI 引擎启用状态与模型元数据（不暴露任何密钥）。
     */
    public AiStatusInfo getAiStatus() {
        Optional<AiCopilotProvider> active = findActiveProvider();
        return new AiStatusInfo(
                active.isPresent(),
                active.map(AiCopilotProvider::getProviderId).orElse(null),
                active.map(AiCopilotProvider::getDisplayName).orElse(null),
                config.getChatModel(),
                config.getEmbeddingModel()
        );
    }

    /**
     * 在后台工作线程池提交异步任务（供 SSE 控制器使用）。
     */
    public void submitAsync(Runnable task) {
        executorService.submit(task);
    }

    /**
     * 坐席侧边栏流式生成推荐回复并落库交互记录。
     */
    public AiInteractionEntity streamCopilotSuggest(
            Long conversationId,
            Long agentId,
            Consumer<String> deltaConsumer
    ) {
        AiCopilotProvider provider = findActiveProvider()
                .orElseThrow(() -> new WeftiqException(ErrorCode.AI_NOT_CONFIGURED));

        ConversationEntity conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new WeftiqException(ErrorCode.CONVERSATION_NOT_FOUND, "会话不存在: " + conversationId);
        }

        List<MessageEntity> recentMessages = loadRecentPublicMessages(conversationId);
        MessageEntity latestVisitorMsg = findLatestVisitorMessage(recentMessages);
        List<AiChatMessage> history = toChatHistory(recentMessages);
        String userPrompt = history.isEmpty()
                ? "当前尚无历史消息，请为客服坐席生成一条礼貌简洁的开场问候语。"
                : COPILOT_INSTRUCTION;

        AiGenerateRequest request = new AiGenerateRequest(
                conversationId,
                "copilot_suggest",
                config.getSystemPrompt(),
                history,
                userPrompt
        );

        long startNanos = System.nanoTime();
        try {
            AiGenerateResult result = provider.generateStream(request, deltaConsumer);
            return saveSuccessInteraction(
                    conversationId,
                    latestVisitorMsg != null ? latestVisitorMsg.getId() : null,
                    null,
                    agentId,
                    "copilot_suggest",
                    provider.getProviderId(),
                    result,
                    latestVisitorMsg != null ? latestVisitorMsg.getContent() : null,
                    "pending"
            );
        } catch (Exception ex) {
            saveFailedInteraction(
                    conversationId,
                    latestVisitorMsg != null ? latestVisitorMsg.getId() : null,
                    agentId,
                    "copilot_suggest",
                    provider.getProviderId(),
                    latestVisitorMsg != null ? latestVisitorMsg.getContent() : null,
                    false,
                    null,
                    elapsedMs(startNanos),
                    ex.getMessage()
            );
            throw ex;
        }
    }

    /**
     * 更新坐席对 AI 推荐回复的采纳状态（adopted / edited / rejected）。
     */
    public AiInteractionEntity updateAdoption(Long interactionId, String adoptionStatus, Long replyMessageId) {
        String normalized = adoptionStatus == null ? "" : adoptionStatus.trim();
        if (!ALLOWED_ADOPTION_STATUSES.contains(normalized)) {
            throw new WeftiqException(ErrorCode.BAD_REQUEST, "不支持的采纳状态: " + adoptionStatus);
        }
        AiInteractionEntity existing = aiInteractionMapper.selectById(interactionId);
        if (existing == null) {
            throw new WeftiqException(ErrorCode.AI_INTERACTION_NOT_FOUND);
        }
        existing.setAdoptionStatus(normalized);
        if (replyMessageId != null) {
            existing.setReplyMessageId(replyMessageId);
        }
        aiInteractionMapper.updateById(existing);
        return existing;
    }

    /**
     * 查询会话最近的 AI 协同交互记录。
     */
    public List<AiInteractionEntity> listInteractions(Long conversationId, int limit) {
        ConversationEntity conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new WeftiqException(ErrorCode.CONVERSATION_NOT_FOUND, "会话不存在: " + conversationId);
        }
        int safeLimit = Math.min(Math.max(limit, 1), 50);
        return aiInteractionMapper.selectList(
                new LambdaQueryWrapper<AiInteractionEntity>()
                        .eq(AiInteractionEntity::getConversationId, conversationId)
                        .orderByDesc(AiInteractionEntity::getCreatedAt)
                        .last("LIMIT " + safeLimit)
        );
    }

    @Override
    public void onVisitorMessageReceived(Long conversationId, Long triggerMessageId) {
        if (!isAiAutoReplyEnabled()) {
            return;
        }
        executorService.submit(() -> handleAutoReplySafely(conversationId, triggerMessageId));
    }

    /**
     * 供单元测试同步验证自动接待与转人工逻辑的内部入口。
     */
    public void handleAutoReplySafely(Long conversationId, Long triggerMessageId) {
        try {
            handleAutoReply(conversationId, triggerMessageId);
        } catch (Exception ex) {
            log.error("执行 AI 自动接待任务异常，conversationId={}", conversationId, ex);
        }
    }

    private void handleAutoReply(Long conversationId, Long triggerMessageId) {
        Optional<AiCopilotProvider> providerOpt = findActiveProvider();
        if (providerOpt.isEmpty()) {
            return;
        }
        AiCopilotProvider provider = providerOpt.get();

        ConversationEntity conv = conversationMapper.selectById(conversationId);
        if (conv == null || !"bot".equals(conv.getStatus())) {
            return;
        }
        ChannelEntity channel = channelMapper.selectById(conv.getChannelId());
        if (channel == null || !"auto_reply".equals(channel.getAiMode())) {
            return;
        }

        MessageEntity triggerMsg = triggerMessageId != null ? messageMapper.selectById(triggerMessageId) : null;
        String inputText = triggerMsg != null ? triggerMsg.getContent() : null;

        // 1. 命中转人工关键词时，直接触发转人工、记录交互并下发安抚提示
        if (matchesHandoffKeyword(inputText)) {
            boolean handedOff = transitionBotToHuman(conversationId);
            if (handedOff) {
                AiInteractionEntity record = new AiInteractionEntity();
                record.setConversationId(conversationId);
                record.setTriggerMessageId(triggerMessageId);
                record.setMode("auto_reply");
                record.setProviderId(provider.getProviderId());
                record.setModelName(safeModelName());
                record.setInputText(truncate(inputText, 500));
                record.setOutputText(KEYWORD_HANDOFF_NOTICE);
                record.setCitations(List.of());
                record.setAdoptionStatus("rejected");
                record.setHandoffTriggered(true);
                record.setHandoffReason("keyword");
                record.setPromptTokens(0);
                record.setCompletionTokens(0);
                record.setLatencyMs(0);
                record.setStatus("success");
                aiInteractionMapper.insert(record);
                outboundMessageService.sendFromAi(new SendAiMessageCommand(conversationId, KEYWORD_HANDOFF_NOTICE, false));
            }
            return;
        }

        // 2. 调用大模型生成回复并经全渠道出站引擎发送
        List<MessageEntity> recentMessages = loadRecentPublicMessages(conversationId);
        AiGenerateRequest request = new AiGenerateRequest(
                conversationId,
                "auto_reply",
                config.getSystemPrompt(),
                toChatHistory(recentMessages),
                null
        );

        long startNanos = System.nanoTime();
        try {
            AiGenerateResult result = provider.generate(request);
            Optional<MessageEntity> sentOpt = outboundMessageService.sendFromAi(
                    new SendAiMessageCommand(conversationId, result.content(), true)
            );
            if (sentOpt.isPresent()) {
                saveSuccessInteraction(
                        conversationId,
                        triggerMessageId,
                        sentOpt.get().getId(),
                        null,
                        "auto_reply",
                        provider.getProviderId(),
                        result,
                        inputText,
                        "sent_auto"
                );
            }
        } catch (Exception ex) {
            log.warn("AI 自动回复调用失败，将自动兜底转人工，conversationId={}, reason={}", conversationId, ex.getMessage());
            saveFailedInteraction(
                    conversationId,
                    triggerMessageId,
                    null,
                    "auto_reply",
                    provider.getProviderId(),
                    inputText,
                    true,
                    "provider_error",
                    elapsedMs(startNanos),
                    ex.getMessage()
            );
            if (transitionBotToHuman(conversationId)) {
                outboundMessageService.sendFromAi(new SendAiMessageCommand(conversationId, ERROR_HANDOFF_NOTICE, false));
            }
        }
    }

    private boolean transitionBotToHuman(Long conversationId) {
        ConversationEntity updated = transactionTemplate.execute(status -> {
            ConversationEntity locked = conversationMapper.selectOne(
                    new LambdaQueryWrapper<ConversationEntity>()
                            .eq(ConversationEntity::getId, conversationId)
                            .last("FOR UPDATE")
            );
            if (locked == null || !"bot".equals(locked.getStatus())) {
                return null;
            }
            Optional<Long> assignedAgentId = routingStrategy.assignAgent(locked.getChannelId(), locked.getVisitorId());
            locked.setAssigneeAgentId(assignedAgentId.orElse(null));
            locked.setStatus(assignedAgentId.isPresent() ? "open" : "queued");
            locked.setHandlingMode("human");
            conversationMapper.updateById(locked);
            return locked;
        });

        if (updated == null) {
            return false;
        }

        eventPublisher.publishToAgents(
                null,
                new RealtimeEvent("conversation.updated", RealtimeEventPayloads.toConversationPayload(updated))
        );
        return true;
    }

    private Optional<AiCopilotProvider> findActiveProvider() {
        return providers.stream().filter(AiCopilotProvider::isEnabled).findFirst();
    }

    private List<MessageEntity> loadRecentPublicMessages(Long conversationId) {
        int limit = Math.min(Math.max(config.getMaxContextMessages(), 2), 30);
        List<MessageEntity> descList = messageMapper.selectList(
                new LambdaQueryWrapper<MessageEntity>()
                        .eq(MessageEntity::getConversationId, conversationId)
                        .eq(MessageEntity::getVisibility, "public")
                        .orderByDesc(MessageEntity::getSeq)
                        .last("LIMIT " + limit)
        );
        List<MessageEntity> ascList = new ArrayList<>(descList);
        Collections.reverse(ascList);
        return ascList;
    }

    private List<AiChatMessage> toChatHistory(List<MessageEntity> messages) {
        List<AiChatMessage> history = new ArrayList<>();
        for (MessageEntity msg : messages) {
            if (msg.getContent() == null || msg.getContent().isBlank()) {
                continue;
            }
            if ("visitor".equals(msg.getSenderType())) {
                history.add(new AiChatMessage("user", msg.getContent().trim()));
            } else if ("agent".equals(msg.getSenderType()) || "ai".equals(msg.getSenderType())) {
                history.add(new AiChatMessage("assistant", msg.getContent().trim()));
            }
        }
        return history;
    }

    private MessageEntity findLatestVisitorMessage(List<MessageEntity> ascMessages) {
        for (int i = ascMessages.size() - 1; i >= 0; i--) {
            MessageEntity msg = ascMessages.get(i);
            if ("visitor".equals(msg.getSenderType())) {
                return msg;
            }
        }
        return null;
    }

    private boolean matchesHandoffKeyword(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String lower = text.toLowerCase();
        for (String keyword : config.resolveHandoffKeywordList()) {
            if (!keyword.isBlank() && lower.contains(keyword.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    private AiInteractionEntity saveSuccessInteraction(
            Long conversationId,
            Long triggerMessageId,
            Long replyMessageId,
            Long agentId,
            String mode,
            String providerId,
            AiGenerateResult result,
            String inputText,
            String adoptionStatus
    ) {
        AiInteractionEntity entity = new AiInteractionEntity();
        entity.setConversationId(conversationId);
        entity.setTriggerMessageId(triggerMessageId);
        entity.setReplyMessageId(replyMessageId);
        entity.setAgentId(agentId);
        entity.setMode(mode);
        entity.setProviderId(providerId);
        entity.setModelName(result.modelName() != null && !result.modelName().isBlank() ? result.modelName() : safeModelName());
        entity.setInputText(truncate(inputText, 500));
        entity.setOutputText(result.content());
        entity.setCitations(result.citations() != null ? result.citations() : List.of());
        entity.setAdoptionStatus(adoptionStatus);
        entity.setHandoffTriggered(false);
        entity.setPromptTokens(Math.max(0, result.promptTokens()));
        entity.setCompletionTokens(Math.max(0, result.completionTokens()));
        entity.setLatencyMs(Math.max(0, result.latencyMs()));
        entity.setStatus("success");
        aiInteractionMapper.insert(entity);
        return entity;
    }

    private void saveFailedInteraction(
            Long conversationId,
            Long triggerMessageId,
            Long agentId,
            String mode,
            String providerId,
            String inputText,
            boolean handoffTriggered,
            String handoffReason,
            int latencyMs,
            String errorMessage
    ) {
        AiInteractionEntity entity = new AiInteractionEntity();
        entity.setConversationId(conversationId);
        entity.setTriggerMessageId(triggerMessageId);
        entity.setAgentId(agentId);
        entity.setMode(mode);
        entity.setProviderId(providerId);
        entity.setModelName(safeModelName());
        entity.setInputText(truncate(inputText, 500));
        entity.setCitations(List.of());
        entity.setAdoptionStatus("rejected");
        entity.setHandoffTriggered(handoffTriggered);
        entity.setHandoffReason(handoffReason);
        entity.setPromptTokens(0);
        entity.setCompletionTokens(0);
        entity.setLatencyMs(latencyMs);
        entity.setStatus("failed");
        entity.setErrorMessage(truncate(errorMessage, 500));
        aiInteractionMapper.insert(entity);
    }

    private String safeModelName() {
        return config.getChatModel() != null && !config.getChatModel().isBlank()
                ? config.getChatModel().trim()
                : "unknown";
    }

    private static int elapsedMs(long startNanos) {
        return (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    @Override
    public void destroy() {
        executorService.shutdownNow();
    }

    public record AiStatusInfo(
            boolean enabled,
            String providerId,
            String displayName,
            String chatModel,
            String embeddingModel
    ) {
    }
}
