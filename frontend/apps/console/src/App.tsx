import { useMemo } from "react";
import { QueryClient, QueryClientProvider, useQuery } from "@tanstack/react-query";
import { createPluginRegistry, type WeftiqPlugin, type WeftiqPluginRegistry } from "@weftiq/plugin-api";
import { Globe, MessageSquare, Plug, Radio } from "lucide-react";
import { useTranslation } from "react-i18next";
import { BrowserRouter, NavLink, Navigate, Route, Routes } from "react-router-dom";
import { fetchSystemInfo } from "./api/system";
import { cn } from "./lib/utils";
import { type AgentStatus, useWorkspaceStore } from "./stores/useWorkspaceStore";

const queryClient = new QueryClient();

function InboxPage({ registry }: { registry: WeftiqPluginRegistry }) {
  const { t } = useTranslation();
  const activeConversationId = useWorkspaceStore((state) => state.activeConversationId);

  return (
    <div className="grid h-full grid-cols-1 gap-4 lg:grid-cols-3">
      <section className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
        <h2 className="text-base font-semibold text-slate-900">{t("inbox.title")}</h2>
        <p className="mt-2 text-sm text-slate-500">{t("inbox.empty")}</p>
      </section>
      <aside className="rounded-xl border border-slate-200 bg-white p-5">
        <h2 className="text-base font-semibold text-slate-900">{t("inbox.copilotTitle")}</h2>
        {registry.agentSidebarPanels.length === 0 ? (
          <p className="mt-2 text-sm text-slate-500">{t("inbox.copilotEmpty")}</p>
        ) : (
          <div className="mt-3 space-y-3">
            {registry.agentSidebarPanels.map((panel) => {
              const PanelComponent = panel.component;
              return (
                <div key={panel.id} className="rounded-lg border border-slate-100 p-3">
                  <div className="mb-2 text-xs font-medium text-slate-500">{panel.title}</div>
                  <PanelComponent conversationId={activeConversationId} />
                </div>
              );
            })}
          </div>
        )}
      </aside>
    </div>
  );
}

function ChannelsPage() {
  const { t } = useTranslation();
  const { data } = useQuery({
    queryKey: ["system-info"],
    queryFn: fetchSystemInfo,
    retry: false,
  });

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5">
      <h2 className="text-base font-semibold text-slate-900">{t("channels.title")}</h2>
      <p className="mt-1 text-sm text-slate-500">{t("channels.description")}</p>
      <div className="mt-4 flex flex-wrap gap-2">
        {(data?.channels ?? ["web-widget"]).map((channel) => (
          <span
            key={channel}
            className="inline-flex items-center gap-1.5 rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-700"
          >
            <Radio className="h-3.5 w-3.5 text-emerald-600" />
            {channel}
          </span>
        ))}
      </div>
    </section>
  );
}

function ConsoleShell({ registry }: { registry: WeftiqPluginRegistry }) {
  const { t, i18n } = useTranslation();
  const agentStatus = useWorkspaceStore((state) => state.agentStatus);
  const setAgentStatus = useWorkspaceStore((state) => state.setAgentStatus);

  const { data: systemInfo, isError } = useQuery({
    queryKey: ["system-info"],
    queryFn: fetchSystemInfo,
    retry: false,
  });

  const toggleLanguage = () => {
    void i18n.changeLanguage(i18n.language === "zh-CN" ? "en-US" : "zh-CN");
  };

  const statuses: AgentStatus[] = ["online", "busy", "offline"];

  return (
    <div className="flex min-h-screen bg-slate-50">
      <aside className="flex w-60 flex-col border-r border-slate-200 bg-white p-4">
        <div className="mb-6">
          <div className="text-lg font-semibold tracking-tight text-slate-900">{t("brand")}</div>
          <div className="mt-1 text-xs text-slate-500">
            {systemInfo?.edition.displayName ?? "Weftiq Community"}{" "}
            {systemInfo?.edition.version ?? "0.1.0"}
          </div>
        </div>

        <nav className="flex-1 space-y-1">
          <NavLink
            to="/inbox"
            className={({ isActive }) =>
              cn(
                "flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                isActive ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100",
              )
            }
          >
            <MessageSquare className="h-4 w-4" />
            {t("nav.inbox")}
          </NavLink>
          <NavLink
            to="/channels"
            className={({ isActive }) =>
              cn(
                "flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                isActive ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100",
              )
            }
          >
            <Plug className="h-4 w-4" />
            {t("nav.channels")}
          </NavLink>
          {registry.navItems.map((item) => (
            <NavLink
              key={item.id}
              to={item.path}
              className={({ isActive }) =>
                cn(
                  "flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                  isActive ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100",
                )
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="space-y-2 border-t border-slate-100 pt-3 text-xs text-slate-500">
          <div className="flex items-center gap-2">
            <span
              className={cn(
                "h-2 w-2 rounded-full",
                systemInfo ? "bg-emerald-500" : isError ? "bg-amber-500" : "bg-slate-300",
              )}
            />
            <span>{systemInfo ? t("system.connected") : t("system.disconnected")}</span>
          </div>
          <div>
            {t("system.extensions")}: {systemInfo?.extensions.length ?? 0} / {registry.plugins.length}
          </div>
        </div>
      </aside>

      <div className="flex flex-1 flex-col">
        <header className="flex items-center justify-between border-b border-slate-200 bg-white px-6 py-3">
          <p className="text-sm text-slate-600">{t("subtitle")}</p>
          <div className="flex items-center gap-3">
            <div className="flex rounded-lg border border-slate-200 p-0.5 text-xs">
              {statuses.map((status) => (
                <button
                  key={status}
                  type="button"
                  onClick={() => setAgentStatus(status)}
                  className={cn(
                    "rounded-md px-2.5 py-1 font-medium transition-colors",
                    agentStatus === status
                      ? "bg-slate-900 text-white"
                      : "text-slate-600 hover:bg-slate-100",
                  )}
                >
                  {t(`status.${status}`)}
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={toggleLanguage}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <Globe className="h-3.5 w-3.5" />
              {i18n.language === "zh-CN" ? "EN" : "中文"}
            </button>
          </div>
        </header>

        <main className="flex-1 p-6">
          <Routes>
            <Route path="/" element={<Navigate to="/inbox" replace />} />
            <Route path="/inbox" element={<InboxPage registry={registry} />} />
            <Route path="/channels" element={<ChannelsPage />} />
            {registry.routes.map((route) => {
              const RouteComponent = route.component;
              return <Route key={route.path} path={route.path} element={<RouteComponent />} />;
            })}
          </Routes>
        </main>
      </div>
    </div>
  );
}

export interface WeftiqConsoleAppProps {
  plugins?: WeftiqPlugin[];
}

/**
 * Reusable console application shell. weftiq-ee mounts this shell with EE plugins.
 */
export function WeftiqConsoleApp({ plugins = [] }: WeftiqConsoleAppProps) {
  const registry = useMemo(() => createPluginRegistry(plugins), [plugins]);

  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <ConsoleShell registry={registry} />
      </BrowserRouter>
    </QueryClientProvider>
  );
}

export default WeftiqConsoleApp;
