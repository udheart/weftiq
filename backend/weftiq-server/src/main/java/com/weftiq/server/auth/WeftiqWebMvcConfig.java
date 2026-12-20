package com.weftiq.server.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 拦截器与单 Jar 模式下浮窗静态脚本跨域配置。
 */
@Configuration
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WeftiqWebMvcConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    public WeftiqWebMvcConfig(AuthInterceptor authInterceptor) {
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns(
                        "/api/v1/system/info",
                        "/api/v1/auth/status",
                        "/api/v1/auth/setup",
                        "/api/v1/auth/login",
                        "/api/v1/widget/**",
                        "/api/v1/webhooks/**",
                        "/api/v1/media/*/*/*"
                );
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/weftiq-widget.iife.js")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "HEAD");
    }
}
