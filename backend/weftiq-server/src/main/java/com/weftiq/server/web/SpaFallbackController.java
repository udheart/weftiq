package com.weftiq.server.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 单 Jar 一体化部署模式的前端 SPA 路由回退控制器。
 * 仅当打包产物中内嵌了 classpath:/static/index.html 时激活，将前端页面路由转发至 index.html，不干扰 API / WS / Actuator。
 */
@Controller
@ConditionalOnResource(resources = "classpath:/static/index.html")
public class SpaFallbackController {

    @GetMapping({
            "/{path:^(?!api|ws|actuator|v3|swagger-ui|error)[^\\.]*$}",
            "/{p1:^(?!api|ws|actuator|v3|swagger-ui|error)[^\\.]*$}/{p2:[^\\.]*$}"
    })
    public String forwardSpa() {
        return "forward:/index.html";
    }
}
