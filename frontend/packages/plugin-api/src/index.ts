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

/**
 * Extension contract implemented by community plugins or weftiq-ee modules.
 */
export interface WeftiqPlugin {
  id: string;
  name: string;
  navItems?: WeftiqNavItem[];
  routes?: WeftiqRouteDefinition[];
  agentSidebarPanels?: WeftiqSidebarPanel[];
}

export interface WeftiqPluginRegistry {
  plugins: readonly WeftiqPlugin[];
  navItems: readonly WeftiqNavItem[];
  routes: readonly WeftiqRouteDefinition[];
  agentSidebarPanels: readonly WeftiqSidebarPanel[];
}

export function createPluginRegistry(plugins: WeftiqPlugin[] = []): WeftiqPluginRegistry {
  const navItems = plugins
    .flatMap((plugin) => plugin.navItems ?? [])
    .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

  const routes = plugins.flatMap((plugin) => plugin.routes ?? []);

  const agentSidebarPanels = plugins
    .flatMap((plugin) => plugin.agentSidebarPanels ?? [])
    .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

  return {
    plugins,
    navItems,
    routes,
    agentSidebarPanels,
  };
}
