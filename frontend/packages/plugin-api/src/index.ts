import type { ComponentType } from "react";

export interface WeftiqNavItem {
  id: string;
  label: string;
  path: string;
  order?: number;
}

export interface WeftiqRouteDefinition {
  path: string;
  component: ComponentType;
}

export interface WeftiqSidebarPanel {
  id: string;
  title: string;
  component: ComponentType<{ conversationId: string | null }>;
  order?: number;
}

export interface WeftiqChannelConfigProps {
  mode: "create" | "edit";
  channelKey: string;
  config: Record<string, unknown>;
  onChange: (nextConfig: Record<string, unknown>) => void;
}

export interface WeftiqChannelExtraProps {
  channelKey: string;
  config: Record<string, unknown>;
}

/**
 * 扩展渠道类型描述：允许企业版或社区插件向「渠道接入」页注册新的渠道类型、配置表单与卡片附加信息。
 */
export interface WeftiqChannelTypeDefinition {
  type: string;
  label: string;
  description?: string;
  defaultConfig?: Record<string, unknown>;
  configForm?: ComponentType<WeftiqChannelConfigProps>;
  cardExtra?: ComponentType<WeftiqChannelExtraProps>;
  order?: number;
}

/**
 * 前端插件扩展契约，供社区插件或企业版模块注册路由、菜单、坐席侧栏面板与渠道类型。
 */
export interface WeftiqPlugin {
  id: string;
  name: string;
  navItems?: WeftiqNavItem[];
  routes?: WeftiqRouteDefinition[];
  agentSidebarPanels?: WeftiqSidebarPanel[];
  channelTypes?: WeftiqChannelTypeDefinition[];
}

export interface WeftiqPluginRegistry {
  plugins: readonly WeftiqPlugin[];
  navItems: readonly WeftiqNavItem[];
  routes: readonly WeftiqRouteDefinition[];
  agentSidebarPanels: readonly WeftiqSidebarPanel[];
  channelTypes: readonly WeftiqChannelTypeDefinition[];
}

export function createPluginRegistry(plugins: WeftiqPlugin[] = []): WeftiqPluginRegistry {
  const navItems = plugins
    .flatMap((plugin) => plugin.navItems ?? [])
    .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

  const routes = plugins.flatMap((plugin) => plugin.routes ?? []);

  const agentSidebarPanels = plugins
    .flatMap((plugin) => plugin.agentSidebarPanels ?? [])
    .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

  const channelTypes = plugins
    .flatMap((plugin) => plugin.channelTypes ?? [])
    .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

  return {
    plugins,
    navItems,
    routes,
    agentSidebarPanels,
    channelTypes,
  };
}
