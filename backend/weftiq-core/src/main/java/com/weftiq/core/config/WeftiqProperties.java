package com.weftiq.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "weftiq")
public class WeftiqProperties {

    private String version = "0.1.0-SNAPSHOT";

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }
}
