package com.weftiq.core.system;

import com.weftiq.spi.AiCopilotProvider;
import com.weftiq.spi.ChannelAdapter;
import com.weftiq.spi.EditionInfoProvider;
import com.weftiq.spi.WeftiqExtension;
import java.util.List;

public class SystemInfoService {

    private final EditionInfoProvider editionInfoProvider;
    private final List<ChannelAdapter> channelAdapters;
    private final List<AiCopilotProvider> aiCopilotProviders;
    private final List<WeftiqExtension> extensions;

    public SystemInfoService(
            EditionInfoProvider editionInfoProvider,
            List<ChannelAdapter> channelAdapters,
            List<AiCopilotProvider> aiCopilotProviders,
            List<WeftiqExtension> extensions
    ) {
        this.editionInfoProvider = editionInfoProvider;
        this.channelAdapters = channelAdapters;
        this.aiCopilotProviders = aiCopilotProviders;
        this.extensions = extensions;
    }

    public SystemInfo getSystemInfo() {
        return new SystemInfo(
                editionInfoProvider.getEditionInfo(),
                channelAdapters.stream()
                        .filter(ChannelAdapter::isEnabled)
                        .map(ChannelAdapter::getChannelType)
                        .toList(),
                aiCopilotProviders.stream()
                        .filter(AiCopilotProvider::isEnabled)
                        .map(AiCopilotProvider::getProviderId)
                        .toList(),
                extensions.stream()
                        .map(WeftiqExtension::getId)
                        .toList()
        );
    }
}
