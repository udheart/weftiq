package com.weftiq.core.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 织脉系统核心配置属性。
 */
@ConfigurationProperties(prefix = "weftiq")
public class WeftiqProperties {

    private String version = "0.1.0-SNAPSHOT";
    private Auth auth = new Auth();
    private Ai ai = new Ai();
    private Storage storage = new Storage();

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public Auth getAuth() {
        return auth;
    }

    public void setAuth(Auth auth) {
        this.auth = auth;
    }

    public Ai getAi() {
        return ai;
    }

    public void setAi(Ai ai) {
        this.ai = ai;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    /**
     * 认证与令牌签发配置。
     */
    public static class Auth {

        private String jwtSecret = "";
        private long tokenTtlHours = 24;

        public String getJwtSecret() {
            return jwtSecret;
        }

        public void setJwtSecret(String jwtSecret) {
            this.jwtSecret = jwtSecret;
        }

        public long getTokenTtlHours() {
            return tokenTtlHours;
        }

        public void setTokenTtlHours(long tokenTtlHours) {
            this.tokenTtlHours = tokenTtlHours;
        }
    }

    /**
     * AI 协同问答与模型接入配置（兼容 OpenAI 协议）。
     */
    public static class Ai {

        private boolean enabled = false;
        private String baseUrl = "https://api.deepseek.com/v1";
        private String apiKey = "";
        private String chatModel = "deepseek-chat";
        private String embeddingBaseUrl = "";
        private String embeddingApiKey = "";
        private String embeddingModel = "";
        private String systemPrompt = "你是织脉客服系统的专业智能客服助手。请基于对话上下文，用简洁、礼貌、准确的中文回答访客问题；如涉及具体订单、退款或无法确认的业务细节，请如实说明并引导转人工客服。";
        private int timeoutSeconds = 30;
        private int maxContextMessages = 12;
        private String handoffKeywords = "转人工,人工客服,投诉,找人工,真人客服";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getChatModel() {
            return chatModel;
        }

        public void setChatModel(String chatModel) {
            this.chatModel = chatModel;
        }

        public String getEmbeddingBaseUrl() {
            return embeddingBaseUrl;
        }

        public void setEmbeddingBaseUrl(String embeddingBaseUrl) {
            this.embeddingBaseUrl = embeddingBaseUrl;
        }

        public String getEmbeddingApiKey() {
            return embeddingApiKey;
        }

        public void setEmbeddingApiKey(String embeddingApiKey) {
            this.embeddingApiKey = embeddingApiKey;
        }

        public String getEmbeddingModel() {
            return embeddingModel;
        }

        public void setEmbeddingModel(String embeddingModel) {
            this.embeddingModel = embeddingModel;
        }

        public String getSystemPrompt() {
            return systemPrompt;
        }

        public void setSystemPrompt(String systemPrompt) {
            this.systemPrompt = systemPrompt;
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }

        public int getMaxContextMessages() {
            return maxContextMessages;
        }

        public void setMaxContextMessages(int maxContextMessages) {
            this.maxContextMessages = maxContextMessages;
        }

        public String getHandoffKeywords() {
            return handoffKeywords;
        }

        public void setHandoffKeywords(String handoffKeywords) {
            this.handoffKeywords = handoffKeywords;
        }

        /**
         * 解析向量化接口地址，留空时自动复用聊天模型 baseUrl。
         */
        public String resolveEmbeddingBaseUrl() {
            return embeddingBaseUrl != null && !embeddingBaseUrl.isBlank() ? embeddingBaseUrl : baseUrl;
        }

        /**
         * 解析向量化接口密钥，留空时自动复用聊天模型 apiKey。
         */
        public String resolveEmbeddingApiKey() {
            return embeddingApiKey != null && !embeddingApiKey.isBlank() ? embeddingApiKey : apiKey;
        }

        /**
         * 拆分转人工触发关键词列表。
         */
        public List<String> resolveHandoffKeywordList() {
            if (handoffKeywords == null || handoffKeywords.isBlank()) {
                return List.of();
            }
            return Arrays.stream(handoffKeywords.split("[,，]"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }

    /**
     * 富媒体附件存储配置。
     */
    public static class Storage {

        private String localDir = "./data/uploads";
        private int maxFileSizeMb = 10;

        public String getLocalDir() {
            return localDir;
        }

        public void setLocalDir(String localDir) {
            this.localDir = localDir;
        }

        public int getMaxFileSizeMb() {
            return maxFileSizeMb;
        }

        public void setMaxFileSizeMb(int maxFileSizeMb) {
            this.maxFileSizeMb = maxFileSizeMb;
        }
    }
}
