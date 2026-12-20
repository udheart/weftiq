package com.weftiq.core.autoconfigure;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.agent.AgentService;
import com.weftiq.core.ai.AiAssistantService;
import com.weftiq.core.ai.AiAutoReplyTrigger;
import com.weftiq.core.auth.AuthService;
import com.weftiq.core.channel.ChannelService;
import com.weftiq.core.channel.WebhookChannelAdapter;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.conversation.ConversationService;
import com.weftiq.core.dashboard.DashboardService;
import com.weftiq.core.messaging.InboundMessageService;
import com.weftiq.core.messaging.OutboundMessageService;
import com.weftiq.core.persistence.handler.WeftiqMetaObjectHandler;
import com.weftiq.core.persistence.mapper.AgentMapper;
import com.weftiq.core.persistence.mapper.AiInteractionMapper;
import com.weftiq.core.persistence.mapper.ChannelMapper;
import com.weftiq.core.persistence.mapper.ConversationMapper;
import com.weftiq.core.persistence.mapper.MessageMapper;
import com.weftiq.core.persistence.mapper.QuickReplyMapper;
import com.weftiq.core.persistence.mapper.VisitorIdentityMapper;
import com.weftiq.core.persistence.mapper.VisitorMapper;
import com.weftiq.core.quickreply.QuickReplyService;
import com.weftiq.core.routing.LeastLoadedRoutingStrategy;
import com.weftiq.core.visitor.VisitorService;
import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.auth.AuthTokenService;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.routing.ConversationRoutingStrategy;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 持久层与核心业务服务自动装配配置。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
@MapperScan("com.weftiq.core.persistence.mapper")
public class WeftiqPersistenceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }

    @Bean
    @ConditionalOnMissingBean(MetaObjectHandler.class)
    public MetaObjectHandler weftiqMetaObjectHandler() {
        return new WeftiqMetaObjectHandler();
    }

    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @ConditionalOnMissingBean(AgentService.class)
    public AgentService agentService(AgentMapper agentMapper, PasswordEncoder passwordEncoder) {
        return new AgentService(agentMapper, passwordEncoder);
    }

    @Bean
    @ConditionalOnMissingBean(AuthService.class)
    public AuthService authService(
            AgentService agentService,
            AgentMapper agentMapper,
            PasswordEncoder passwordEncoder,
            AuthTokenService authTokenService,
            TransactionTemplate transactionTemplate
    ) {
        return new AuthService(agentService, agentMapper, passwordEncoder, authTokenService, transactionTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(ChannelService.class)
    public ChannelService channelService(ChannelMapper channelMapper) {
        return new ChannelService(channelMapper);
    }

    @Bean
    @ConditionalOnMissingBean(name = "webhookChannelAdapter")
    public ChannelAdapter webhookChannelAdapter(ChannelMapper channelMapper, ObjectMapper objectMapper) {
        return new WebhookChannelAdapter(channelMapper, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(ConversationRoutingStrategy.class)
    public ConversationRoutingStrategy conversationRoutingStrategy(
            AgentMapper agentMapper,
            ConversationMapper conversationMapper
    ) {
        return new LeastLoadedRoutingStrategy(agentMapper, conversationMapper);
    }

    @Bean
    @ConditionalOnMissingBean(AiAssistantService.class)
    public AiAssistantService aiAssistantService(
            ObjectProvider<AiCopilotProvider> providers,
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
        return new AiAssistantService(
                providers.orderedStream().toList(),
                properties,
                conversationMapper,
                messageMapper,
                channelMapper,
                aiInteractionMapper,
                routingStrategy,
                outboundMessageService,
                eventPublisher,
                transactionTemplate
        );
    }

    @Bean
    @ConditionalOnMissingBean(InboundMessageService.class)
    public InboundMessageService inboundMessageService(
            ChannelMapper channelMapper,
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            ConversationRoutingStrategy routingStrategy,
            RealtimeEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            ObjectProvider<AiAutoReplyTrigger> aiAutoReplyTriggerProvider
    ) {
        return new InboundMessageService(
                channelMapper,
                visitorMapper,
                visitorIdentityMapper,
                conversationMapper,
                messageMapper,
                routingStrategy,
                eventPublisher,
                objectMapper,
                aiAutoReplyTriggerProvider.getIfAvailable()
        );
    }

    @Bean
    @ConditionalOnMissingBean(OutboundMessageService.class)
    public OutboundMessageService outboundMessageService(
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            AgentMapper agentMapper,
            ChannelMapper channelMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ObjectProvider<ChannelAdapter> channelAdapters,
            RealtimeEventPublisher eventPublisher,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        return new OutboundMessageService(
                conversationMapper,
                messageMapper,
                agentMapper,
                channelMapper,
                visitorIdentityMapper,
                channelAdapters.orderedStream().toList(),
                eventPublisher,
                transactionTemplate,
                objectMapper
        );
    }

    @Bean
    @ConditionalOnMissingBean(ConversationService.class)
    public ConversationService conversationService(
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ChannelMapper channelMapper,
            AgentMapper agentMapper,
            RealtimeEventPublisher eventPublisher
    ) {
        return new ConversationService(
                conversationMapper,
                messageMapper,
                visitorMapper,
                visitorIdentityMapper,
                channelMapper,
                agentMapper,
                eventPublisher
        );
    }

    @Bean
    @ConditionalOnMissingBean(QuickReplyService.class)
    public QuickReplyService quickReplyService(QuickReplyMapper quickReplyMapper) {
        return new QuickReplyService(quickReplyMapper);
    }

    @Bean
    @ConditionalOnMissingBean(DashboardService.class)
    public DashboardService dashboardService(
            ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            AgentMapper agentMapper,
            ChannelMapper channelMapper,
            AiInteractionMapper aiInteractionMapper
    ) {
        return new DashboardService(
                conversationMapper,
                messageMapper,
                agentMapper,
                channelMapper,
                aiInteractionMapper
        );
    }

    @Bean
    @ConditionalOnMissingBean(VisitorService.class)
    public VisitorService visitorService(
            VisitorMapper visitorMapper,
            VisitorIdentityMapper visitorIdentityMapper,
            ConversationMapper conversationMapper,
            ChannelMapper channelMapper
    ) {
        return new VisitorService(visitorMapper, visitorIdentityMapper, conversationMapper, channelMapper);
    }
}
