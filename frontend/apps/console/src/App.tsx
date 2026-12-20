import { useEffect, useMemo } from "react";
import { QueryClient, QueryClientProvider, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { createPluginRegistry, type WeftiqPlugin, type WeftiqPluginRegistry } from "@weftiq/plugin-api";
import { Globe, MessageSquare, Plug, Users } from "lucide-react";
import { useTranslation } from "react-i18next";
import { BrowserRouter, NavLink, Navigate, Route, Routes } from "react-router-dom";
import { listAgents, updateAgentStatus, type AgentStatus } from "./api/agents";
import { fetchSystemInfo } from "./api/system";
import { useAgentWebSocket } from "./hooks/useAgentWebSocket";
import { cn } from "./lib/utils";
import { AgentsPage } from "./pages/AgentsPage";
import { ChannelsPage } from "./pages/ChannelsPage";
import { InboxPage } from "./pages/InboxPage";
import { useWorkspaceStore } from "./stores/useWorkspaceStore";

const queryClient = new QueryClient();

function ConsoleShell({ registry }: { registry: WeftiqPluginRegistry }) {
  const { t, i18n } = useTranslation();
  const qc = useQueryClient();
  const currentAgentId = useWorkspaceStore((state) => state.currentAgentId);
  const agentStatus = useWorkspaceStore((state) => state.agentStatus);
  const wsState = useWorkspaceStore((state) => state.wsState);
  const setCurrentAgentId = useWorkspaceStore((state) => state.setCurrentAgentId);
  const setAgentStatus = useWorkspaceStore((state) => state.setAgentStatus);

  const { data: systemInfo, isError } = useQuery({
    queryKey: ["system-info"],
    queryFn: fetchSystemInfo,
    retry: false,
  });

  const { data: agents = [] } = useQuery({
    queryKey: ["agents"],
    queryFn: listAgents,
    retry: false,
  });

  // 自动选中可用坐席并同步其后端在线状态
  useEffect(() => {
    if (agents.length === 0) {
      if (currentAgentId !== null) {
        setCurrentAgentId(null);
      }
      return;
    }
    const matched = agents.find((a) => a.id === currentAgentId) ?? agents[0];
    if (matched.id !== currentAgentId) {
      setCurrentAgentId(matched.id);
    }
    if (matched.onlineStatus !== agentStatus) {
      setAgentStatus(matched.onlineStatus);
    }
  }, [agents, agentStatus, currentAgentId, setAgentStatus, setCurrentAgentId]);

  useAgentWebSocket(currentAgentId);

  const statusMutation = useMutation({
    mutationFn: (status: AgentStatus) => {
      if (!currentAgentId) {
        return Promise.reject(new Error("未选择坐席"));
      }
      return updateAgentStatus(currentAgentId, status);
    },
    onSuccess: (updated) => {
      setAgentStatus(updated.onlineStatus);
      void qc.invalidateQueries({ queryKey: ["agents"] });
    },
  });

  const toggleLanguage = () => {
    void i18n.changeLanguage(i18n.language === "zh-CN" ? "en-US" : "zh-CN");
  };

  const statuses: AgentStatus[] = ["online", "busy", "offline"];

  return (
    <div className="flex min-h-screen bg-slate-50">
      <aside className="flex w-56 shrink-0 flex-col border-r border-slate-200 bg-white p-4">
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
          <NavLink
            to="/agents"
            className={({ isActive }) =>
              cn(
                "flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                isActive ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100",
              )
            }
          >
            <Users className="h-4 w-4" />
            {t("nav.agents")}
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
          <div className="flex items-center gap-2">
            <span
              className={cn(
                "h-2 w-2 rounded-full",
                wsState === "connected"
                  ? "bg-emerald-500"
                  : wsState === "connecting"
                    ? "bg-amber-400"
                    : "bg-slate-300",
              )}
            />
            <span>{t(`ws.${wsState}`)}</span>
          </div>
          <div>
            {t("system.extensions")}: {systemInfo?.extensions.length ?? 0} / {registry.plugins.length}
          </div>
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-[57px] items-center justify-between border-b border-slate-200 bg-white px-5">
          <p className="truncate text-sm text-slate-600">{t("subtitle")}</p>
          <div className="flex items-center gap-3">
            {agents.length > 0 && (
              <select
                value={currentAgentId ?? ""}
                onChange={(e) => {
                  const next = agents.find((a) => a.id === e.target.value);
                  if (next) {
                    setCurrentAgentId(next.id);
                    setAgentStatus(next.onlineStatus);
                  }
                }}
                className="rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 outline-none focus:border-slate-400"
              >
                {agents.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.displayName} ({a.username})
                  </option>
                ))}
              </select>
            )}

            <div className="flex rounded-lg border border-slate-200 p-0.5 text-xs">
              {statuses.map((status) => (
                <button
                  key={status}
                  type="button"
                  disabled={!currentAgentId || statusMutation.isPending}
                  onClick={() => statusMutation.mutate(status)}
                  className={cn(
                    "rounded-md px-2.5 py-1 font-medium transition-colors disabled:opacity-40",
                    agentStatus === status
                      ? status === "online"
                        ? "bg-emerald-600 text-white"
                        : status === "busy"
                          ? "bg-amber-500 text-white"
                          : "bg-slate-900 text-white"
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

        <main className="flex-1 overflow-auto">
          <Routes>
            <Route path="/" element={<Navigate to="/inbox" replace />} />
            <Route path="/inbox" element={<InboxPage registry={registry} />} />
            <Route path="/channels" element={<ChannelsPage />} />
            <Route path="/agents" element={<AgentsPage />} />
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
 * 可复用的坐席工作台应用外壳，企业版可直接挂载扩展插件。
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
