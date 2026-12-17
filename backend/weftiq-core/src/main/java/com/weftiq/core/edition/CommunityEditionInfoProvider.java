package com.weftiq.core.edition;

import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.spi.EditionInfo;
import com.weftiq.spi.EditionInfoProvider;
import java.util.List;

public class CommunityEditionInfoProvider implements EditionInfoProvider {

    private final WeftiqProperties properties;

    public CommunityEditionInfoProvider(WeftiqProperties properties) {
        this.properties = properties;
    }

    @Override
    public EditionInfo getEditionInfo() {
        return new EditionInfo(
                "CE",
                "Weftiq Community",
                properties.getVersion(),
                List.of("im-core", "web-widget", "agent-console", "plugin-spi")
        );
    }
}
