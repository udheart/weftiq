package com.weftiq.web.auth;

import com.weftiq.spi.auth.PublicEndpointProvider;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 拦截器与单 Jar 模式下浮窗静态脚本跨域配置。
 * 支持通过 {@link PublicEndpointProvider} 动态合并扩展模块与企业版渠道声明的公开回调白名单。
 */
@Configuration
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WeftiqWebMvcConfig implements WebMvcConfigurer {

    private static final List<String> DEFAULT_PUBLIC_PATHS = List.of(
            "/api/v1/system/info",
            "/api/v1/auth/status",
            "/api/v1/auth/setup",
            "/api/v1/auth/login",
            "/api/v1/widget/**",
            "/api/v1/webhooks/**",
            "/api/v1/media/*/*/*"
    );

    private final AuthInterceptor authInterceptor;
    private final ObjectProvider<PublicEndpointProvider> publicEndpointProviders;

    public WeftiqWebMvcConfig(
            AuthInterceptor authInterceptor,
            ObjectProvider<PublicEndpointProvider> publicEndpointProviders
    ) {
        this.authInterceptor = authInterceptor;
        this.publicEndpointProviders = publicEndpointProviders;
    }

    public List<String> resolvePublicPaths() {
        List<String> patterns = new ArrayList<>(DEFAULT_PUBLIC_PATHS);
        publicEndpointProviders.orderedStream().forEach(provider -> {
            List<String> extra = provider.getPublicPathPatterns();
            if (extra != null) {
                for (String pattern : extra) {
                    if (pattern != null && !pattern.isBlank() && !patterns.contains(pattern.trim())) {
                        patterns.add(pattern.trim());
                    }
                }
            }
        });
        return patterns;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns(resolvePublicPaths());
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/weftiq-widget.iife.js")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "HEAD");
    }
}
