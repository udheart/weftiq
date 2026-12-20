package com.weftiq.core.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.ai.OpenAiCompatibleCopilotProvider;
import com.weftiq.core.auth.HmacJwtTokenService;
import com.weftiq.core.channel.WebWidgetChannelAdapter;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.edition.CommunityEditionInfoProvider;
import com.weftiq.core.storage.LocalMediaStorageProvider;
import com.weftiq.core.system.SystemInfoService;
import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.EditionInfoProvider;
import com.weftiq.spi.WeftiqExtension;
import com.weftiq.spi.auth.AuthTokenService;
import com.weftiq.spi.im.RealtimeEvent;
import com.weftiq.spi.im.RealtimeEventPublisher;
import com.weftiq.spi.storage.MediaStorageProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 社区版基础自动装配配置。
 */
@AutoConfiguration
@EnableConfigurationProperties(WeftiqProperties.class)
public class WeftiqCoreAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(EditionInfoProvider.class)
    public EditionInfoProvider editionInfoProvider(WeftiqProperties properties) {
        return new CommunityEditionInfoProvider(properties);
    }

    @Bean
    @ConditionalOnMissingBean(AuthTokenService.class)
    public AuthTokenService authTokenService(
            WeftiqProperties properties,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        return new HmacJwtTokenService(properties, objectMapperProvider.getIfAvailable(ObjectMapper::new));
    }

    @Bean
    @ConditionalOnMissingBean(RealtimeEventPublisher.class)
    public RealtimeEventPublisher noopRealtimeEventPublisher() {
        return new RealtimeEventPublisher() {
            @Override
            public void publishToAgents(Long assigneeAgentId, RealtimeEvent event) {
            }

            @Override
            public void publishToVisitor(Long channelId, String externalUserId, RealtimeEvent event) {
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "webWidgetChannelAdapter")
    public ChannelAdapter webWidgetChannelAdapter(RealtimeEventPublisher realtimeEventPublisher) {
        return new WebWidgetChannelAdapter(realtimeEventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean(name = "openAiCompatibleCopilotProvider")
    public AiCopilotProvider openAiCompatibleCopilotProvider(
            WeftiqProperties properties,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        return new OpenAiCompatibleCopilotProvider(properties, objectMapperProvider.getIfAvailable(ObjectMapper::new));
    }

    @Bean
    @ConditionalOnMissingBean(MediaStorageProvider.class)
    public MediaStorageProvider mediaStorageProvider(WeftiqProperties properties) {
        return new LocalMediaStorageProvider(properties);
    }

    @Bean
    @ConditionalOnMissingBean(SystemInfoService.class)
    public SystemInfoService systemInfoService(
            EditionInfoProvider editionInfoProvider,
            ObjectProvider<ChannelAdapter> channelAdapters,
            ObjectProvider<AiCopilotProvider> aiCopilotProviders,
            ObjectProvider<WeftiqExtension> extensions
    ) {
        return new SystemInfoService(
                editionInfoProvider,
                channelAdapters.orderedStream().toList(),
                aiCopilotProviders.orderedStream().toList(),
                extensions.orderedStream().toList()
        );
    }
}
