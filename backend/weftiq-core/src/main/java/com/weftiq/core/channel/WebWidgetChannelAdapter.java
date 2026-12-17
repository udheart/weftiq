package com.weftiq.core.channel;

import com.weftiq.spi.ChannelAdapter;

public class WebWidgetChannelAdapter implements ChannelAdapter {

    @Override
    public String getChannelType() {
        return "web-widget";
    }

    @Override
    public String getDisplayName() {
        return "Web Widget";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
