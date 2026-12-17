package com.weftiq.core.autoconfigure;

import com.weftiq.core.channel.WebWidgetChannelAdapter;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.core.edition.CommunityEditionInfoProvider;
import com.weftiq.core.system.SystemInfoService;
import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.EditionInfoProvider;
import com.weftiq.spi.WeftiqExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(WeftiqProperties.class)
public class WeftiqCoreAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(EditionInfoProvider.class)
    public EditionInfoProvider editionInfoProvider(WeftiqProperties properties) {
        return new CommunityEditionInfoProvider(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "webWidgetChannelAdapter")
    public ChannelAdapter webWidgetChannelAdapter() {
        return new WebWidgetChannelAdapter();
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
