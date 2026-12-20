package com.weftiq.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 织脉系统核心配置属性。
 */
@ConfigurationProperties(prefix = "weftiq")
public class WeftiqProperties {

    private String version = "0.1.0-SNAPSHOT";
    private Auth auth = new Auth();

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
}
