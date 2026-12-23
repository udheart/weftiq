import { useEffect, useMemo, useState } from "react";
import { QueryClient, QueryClientProvider, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { createPluginRegistry, type WeftiqPlugin, type WeftiqPluginRegistry } from "@weftiq/plugin-api";
import {
  BarChart3,
  Bell,
  BellOff,
  Globe,
  KeyRound,
  LogOut,
  MessageSquare,
  Plug,
  RefreshCw,
  Users,
  Zap,
} from "lucide-react";
import { useTranslation } from "react-i18next";
import { BrowserRouter, NavLink, Navigate, Route, Routes, useNavigate } from "react-router-dom";
import { updateAgentStatus, type AgentStatus } from "./api/agents";
import { fetchAuthStatus, fetchCurrentAgent, logoutCurrentAgent } from "./api/auth";
import { setUnauthorizedListener } from "./api/client";
import { fetchSystemInfo } from "./api/system";
import { ChangePasswordModal } from "./components/ChangePasswordModal";
import { useAgentWebSocket } from "./hooks/useAgentWebSocket";
import {
  isSoundEnabled,
  requestDesktopNotificationPermission,
  setSoundEnabled,
} from "./lib/notification";
import { cn } from "./lib/utils";
import { AgentsPage } from "./pages/AgentsPage";
import { ChannelsPage } from "./pages/ChannelsPage";
import { InboxPage } from "./pages/InboxPage";
import { LoginPage } from "./pages/LoginPage";
import { OverviewPage } from "./pages/OverviewPage";
import { QuickRepliesPage } from "./pages/QuickRepliesPage";
import { SetupPage } from "./pages/SetupPage";
import { useWorkspaceStore } from "./stores/useWorkspaceStore";

const queryClient = new QueryClient();

function ConsoleShell({ registry }: { registry: WeftiqPluginRegistry }) {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const token = useWorkspaceStore((state) => state.token);
  const currentAgent = useWorkspaceStore((state) => state.currentAgent);
  const agentStatus = useWorkspaceStore((state) => state.agentStatus);
  const wsState = useWorkspaceStore((state) => state.wsState);
  const setAgentStatus = useWorkspaceStore((state) => state.setAgentStatus);
  const clearAuthSession = useWorkspaceStore((state) => state.clearAuthSession);
  const [passwordModalOpen, setPasswordModalOpen] = useState(false);
  const [soundOn, setSoundOn] = useState<boolean>(() => isSoundEnabled());

  const { data: systemInfo, isError } = useQuery({
    queryKey: ["system-info"],
    queryFn: fetchSystemInfo,
    retry: false,
  });

  useAgentWebSocket(token);

  const statusMutation = useMutation({
    mutationFn: (status: AgentStatus) => {
      if (!currentAgent) {
        return Promise.reject(new Error("未登录坐席"));
      }
      return updateAgentStatus(currentAgent.id, status);
    },
    onSuccess: (updated) => {
      setAgentStatus(updated.onlineStatus);
      void qc.invalidateQueries({ queryKey: ["agents"] });
    },
  });

  const logoutMutation = useMutation({
    mutationFn: async () => {
      try {
        await logoutCurrentAgent();
      } catch {
        // 即使服务端退出接口异常，仍清理本地登录态
      }
    },
    onSettled: () => {
      clearAuthSession();
      qc.removeQueries({ predicate: (query) => query.queryKey[0] !== "auth-status" });
      qc.setQueryData(["auth-status"], { initialized: true });
      navigate("/login", { replace: true });
    },
  });

  const toggleLanguage = () => {
    void i18n.changeLanguage(i18n.language === "zh-CN" ? "en-US" : "zh-CN");
  };

  const toggleSound = () => {
    const next = !soundOn;
    setSoundOn(next);
    setSoundEnabled(next);
    if (next) {
      requestDesktopNotificationPermission();
    }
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
            to="/overview"
            className={({ isActive }) =>
              cn(
                "flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                isActive ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100",
              )
            }
          >
            <BarChart3 className="h-4 w-4" />
            {t("nav.overview")}
          </NavLink>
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
            to="/quick-replies"
            className={({ isActive }) =>
              cn(
                "flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                isActive ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100",
              )
            }
          >
            <Zap className="h-4 w-4" />
            {t("nav.quickReplies")}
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
            <div className="flex rounded-lg border border-slate-200 p-0.5 text-xs">
              {statuses.map((status) => (
                <button
                  key={status}
                  type="button"
                  disabled={!currentAgent || statusMutation.isPending}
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

            {currentAgent && (
              <div className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1 text-xs">
                <span className="font-medium text-slate-800">{currentAgent.displayName}</span>
                <span className="rounded bg-white px-1.5 py-0.5 text-[11px] text-slate-500">
                  {currentAgent.role === "admin" ? t("role.admin") : t("role.agent")}
                </span>
              </div>
            )}

            <button
              type="button"
              onClick={toggleSound}
              title={soundOn ? "新消息声音与桌面提醒已开启" : "提醒已静音"}
              className={cn(
                "inline-flex items-center justify-center rounded-lg border px-2 py-1.5 text-xs font-medium",
                soundOn
                  ? "border-slate-200 text-slate-700 hover:bg-slate-50"
                  : "border-slate-200 bg-slate-100 text-slate-400 hover:bg-slate-200",
              )}
            >
              {soundOn ? <Bell className="h-3.5 w-3.5" /> : <BellOff className="h-3.5 w-3.5" />}
            </button>

            <button
              type="button"
              onClick={() => setPasswordModalOpen(true)}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50 hover:text-slate-900"
            >
              <KeyRound className="h-3.5 w-3.5" />
              改密
            </button>

            <button
              type="button"
              onClick={toggleLanguage}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <Globe className="h-3.5 w-3.5" />
              {i18n.language === "zh-CN" ? "EN" : "中文"}
            </button>

            <button
              type="button"
              disabled={logoutMutation.isPending}
              onClick={() => logoutMutation.mutate()}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50 hover:text-slate-900 disabled:opacity-50"
            >
              <LogOut className="h-3.5 w-3.5" />
              {t("auth.logout")}
            </button>
          </div>
        </header>

        <main className="flex-1 overflow-auto">
          <Routes>
            <Route path="/" element={<Navigate to="/inbox" replace />} />
            <Route path="/login" element={<Navigate to="/inbox" replace />} />
            <Route path="/setup" element={<Navigate to="/inbox" replace />} />
            <Route path="/overview" element={<OverviewPage />} />
            <Route path="/inbox" element={<InboxPage registry={registry} />} />
            <Route path="/quick-replies" element={<QuickRepliesPage />} />
            <Route path="/channels" element={<ChannelsPage registry={registry} />} />
            <Route path="/agents" element={<AgentsPage />} />
            {registry.routes.map((route) => {
              const RouteComponent = route.component;
              return <Route key={route.path} path={route.path} element={<RouteComponent />} />;
            })}
            <Route path="*" element={<Navigate to="/inbox" replace />} />
          </Routes>
        </main>
        <ChangePasswordModal
          open={passwordModalOpen}
          onClose={() => setPasswordModalOpen(false)}
        />
      </div>
    </div>
  );
}

/**
 * 根路由认证守卫：先校验系统是否已初始化，再校验登录态与当前坐席信息。
 */
function AuthBootstrap({ registry }: { registry: WeftiqPluginRegistry }) {
  const qc = useQueryClient();
  const token = useWorkspaceStore((state) => state.token);
  const currentAgent = useWorkspaceStore((state) => state.currentAgent);
  const setCurrentAgent = useWorkspaceStore((state) => state.setCurrentAgent);
  const clearAuthSession = useWorkspaceStore((state) => state.clearAuthSession);

  useEffect(() => {
    setUnauthorizedListener((reason) => {
      clearAuthSession(reason);
      qc.removeQueries({ predicate: (query) => query.queryKey[0] !== "auth-status" });
    });
    return () => setUnauthorizedListener(null);
  }, [clearAuthSession, qc]);

  const authStatusQuery = useQuery({
    queryKey: ["auth-status"],
    queryFn: fetchAuthStatus,
    retry: false,
  });

  const initialized = authStatusQuery.data?.initialized ?? false;

  const meQuery = useQuery({
    queryKey: ["auth-me", token],
    queryFn: fetchCurrentAgent,
    enabled: initialized && Boolean(token) && !currentAgent,
    retry: false,
  });

  useEffect(() => {
    if (meQuery.data) {
      setCurrentAgent(meQuery.data);
    }
  }, [meQuery.data, setCurrentAgent]);

  if (authStatusQuery.isLoading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 text-sm text-slate-500">
        正在连接织脉服务端...
      </div>
    );
  }

  if (authStatusQuery.isError) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4">
        <div className="w-full max-w-sm rounded-2xl border border-slate-200 bg-white p-6 text-center shadow-sm">
          <h2 className="text-base font-semibold text-slate-900">无法连接后端服务</h2>
          <p className="mt-2 text-xs text-slate-500">
            请确认后端服务（端口 8080）与 MySQL 已正常启动。
          </p>
          <button
            type="button"
            onClick={() => void authStatusQuery.refetch()}
            className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-4 py-2 text-xs font-medium text-white hover:bg-slate-800"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            重新检测
          </button>
        </div>
      </div>
    );
  }

  if (!initialized) {
    return (
      <Routes>
        <Route path="/setup" element={<SetupPage />} />
        <Route path="*" element={<Navigate to="/setup" replace />} />
      </Routes>
    );
  }

  if (!token) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    );
  }

  if (!currentAgent) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 text-sm text-slate-500">
        正在恢复坐席登录态...
      </div>
    );
  }

  return <ConsoleShell registry={registry} />;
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
        <AuthBootstrap registry={registry} />
      </BrowserRouter>
    </QueryClientProvider>
  );
}

export default WeftiqConsoleApp;
