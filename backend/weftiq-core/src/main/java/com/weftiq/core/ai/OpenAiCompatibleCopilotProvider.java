package com.weftiq.core.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ai.AiChatMessage;
import com.weftiq.spi.ai.AiGenerateRequest;
import com.weftiq.spi.ai.AiGenerateResult;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 基于 OpenAI 兼容协议（/chat/completions）的默认 AI 推理实现，
 * 支持 DeepSeek、通义千问、OpenAI、Ollama 等标准厂商的同步与 SSE 流式输出。
 */
public class OpenAiCompatibleCopilotProvider implements AiCopilotProvider {

    public static final String PROVIDER_ID = "openai_compatible";

    private final WeftiqProperties.Ai config;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OpenAiCompatibleCopilotProvider(WeftiqProperties properties, ObjectMapper objectMapper) {
        this(properties.getAi() != null ? properties.getAi() : new WeftiqProperties.Ai(), objectMapper);
    }

    public OpenAiCompatibleCopilotProvider(WeftiqProperties.Ai config, ObjectMapper objectMapper) {
        this.config = config;
        this.objectMapper = objectMapper;
        int connectSec = Math.min(Math.max(config.getTimeoutSeconds(), 5), 15);
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(connectSec))
                .build();
    }

    @Override
    public String getProviderId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayName() {
        return "OpenAI 兼容模型 (" + config.getChatModel() + ")";
    }

    @Override
    public boolean isEnabled() {
        return config.isEnabled()
                && config.getBaseUrl() != null && !config.getBaseUrl().isBlank()
                && config.getChatModel() != null && !config.getChatModel().isBlank();
    }

    @Override
    public AiGenerateResult generate(AiGenerateRequest request) {
        ensureEnabled();
        long startNanos = System.nanoTime();
        try {
            HttpRequest httpRequest = buildChatRequest(request, false);
            HttpResponse<String> response = httpClient.send(
                    httpRequest,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new WeftiqException(
                        ErrorCode.AI_PROVIDER_ERROR,
                        "AI 模型接口返回异常状态 " + response.statusCode() + ": " + truncate(response.body(), 240)
                );
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode choices = root.path("choices");
            String content = choices.isArray() && !choices.isEmpty()
                    ? choices.get(0).path("message").path("content").asText("")
                    : "";
            if (content.isBlank()) {
                throw new WeftiqException(ErrorCode.AI_PROVIDER_ERROR, "AI 模型未返回有效文本内容");
            }

            String modelName = root.path("model").asText(config.getChatModel());
            int promptTokens = root.path("usage").path("prompt_tokens").asInt(0);
            int completionTokens = root.path("usage").path("completion_tokens").asInt(0);
            int latencyMs = elapsedMs(startNanos);

            return new AiGenerateResult(content.trim(), modelName, promptTokens, completionTokens, latencyMs, List.of());
        } catch (WeftiqException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new WeftiqException(ErrorCode.AI_PROVIDER_ERROR, "AI 模型调用被中断");
        } catch (IOException ex) {
            throw new WeftiqException(ErrorCode.AI_PROVIDER_ERROR, "连接 AI 模型服务失败: " + ex.getMessage());
        }
    }

    @Override
    public AiGenerateResult generateStream(AiGenerateRequest request, Consumer<String> deltaConsumer) {
        ensureEnabled();
        long startNanos = System.nanoTime();
        try {
            HttpRequest httpRequest = buildChatRequest(request, true);
            HttpResponse<Stream<String>> response = httpClient.send(
                    httpRequest,
                    HttpResponse.BodyHandlers.ofLines()
            );

            try (Stream<String> lines = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    String errBody = lines.limit(20).collect(Collectors.joining("\n"));
                    throw new WeftiqException(
                            ErrorCode.AI_PROVIDER_ERROR,
                            "AI 模型流式接口返回异常状态 " + response.statusCode() + ": " + truncate(errBody, 240)
                    );
                }

                StringBuilder fullContent = new StringBuilder();
                String modelName = config.getChatModel();
                int promptTokens = 0;
                int completionTokens = 0;

                var iterator = lines.iterator();
                while (iterator.hasNext()) {
                    String rawLine = iterator.next();
                    if (rawLine == null) {
                        continue;
                    }
                    String trimmed = rawLine.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith(":") || !trimmed.startsWith("data:")) {
                        continue;
                    }
                    String data = trimmed.substring(5).trim();
                    if ("[DONE]".equals(data)) {
                        break;
                    }

                    JsonNode chunk = objectMapper.readTree(data);
                    String chunkModel = chunk.path("model").asText("");
                    if (!chunkModel.isBlank()) {
                        modelName = chunkModel;
                    }
                    JsonNode usage = chunk.path("usage");
                    if (usage.isObject()) {
                        promptTokens = usage.path("prompt_tokens").asInt(promptTokens);
                        completionTokens = usage.path("completion_tokens").asInt(completionTokens);
                    }

                    JsonNode choices = chunk.path("choices");
                    if (choices.isArray() && !choices.isEmpty()) {
                        JsonNode deltaContent = choices.get(0).path("delta").path("content");
                        if (deltaContent.isTextual()) {
                            String delta = deltaContent.asText();
                            if (!delta.isEmpty()) {
                                fullContent.append(delta);
                                if (deltaConsumer != null) {
                                    deltaConsumer.accept(delta);
                                }
                            }
                        }
                    }
                }

                String finalText = fullContent.toString().trim();
                if (finalText.isEmpty()) {
                    throw new WeftiqException(ErrorCode.AI_PROVIDER_ERROR, "AI 模型流式响应未返回有效内容");
                }
                return new AiGenerateResult(finalText, modelName, promptTokens, completionTokens, elapsedMs(startNanos), List.of());
            }
        } catch (WeftiqException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new WeftiqException(ErrorCode.AI_PROVIDER_ERROR, "AI 流式推理被中断");
        } catch (IOException ex) {
            throw new WeftiqException(ErrorCode.AI_PROVIDER_ERROR, "连接 AI 流式服务失败: " + ex.getMessage());
        }
    }

    private HttpRequest buildChatRequest(AiGenerateRequest request, boolean stream) throws IOException {
        List<Map<String, String>> messages = new ArrayList<>();
        String sysPrompt = request.systemPrompt() != null && !request.systemPrompt().isBlank()
                ? request.systemPrompt().trim()
                : config.getSystemPrompt();
        if (sysPrompt != null && !sysPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", sysPrompt));
        }
        if (request.history() != null) {
            for (AiChatMessage item : request.history()) {
                if (item != null && item.content() != null && !item.content().isBlank()) {
                    messages.add(Map.of("role", item.role(), "content", item.content()));
                }
            }
        }
        if (request.userPrompt() != null && !request.userPrompt().isBlank()) {
            messages.add(Map.of("role", "user", "content", request.userPrompt().trim()));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.getChatModel().trim());
        body.put("messages", messages);
        body.put("temperature", 0.4);
        body.put("stream", stream);

        String normalizedBase = config.getBaseUrl().trim().replaceAll("/+$", "");
        URI endpoint = URI.create(normalizedBase + "/chat/completions");

        int timeoutSec = Math.max(config.getTimeoutSeconds(), 5);
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(timeoutSec))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", stream ? "text/event-stream" : "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8));

        if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + config.getApiKey().trim());
        }
        return builder.build();
    }

    private void ensureEnabled() {
        if (!isEnabled()) {
            throw new WeftiqException(ErrorCode.AI_NOT_CONFIGURED);
        }
    }

    private static int elapsedMs(long startNanos) {
        return (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() > maxLen ? clean.substring(0, maxLen) + "..." : clean;
    }
}
