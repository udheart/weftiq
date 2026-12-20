package com.weftiq.server.api;

import com.weftiq.core.dashboard.DashboardService;
import com.weftiq.core.dashboard.DashboardService.DashboardOverview;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工作台今日基础数据概览接口。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/overview")
    public DashboardOverview overview() {
        return dashboardService.getTodayOverview();
    }
}
