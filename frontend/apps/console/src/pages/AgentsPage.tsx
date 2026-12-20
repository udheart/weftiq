import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, CheckCircle2, KeyRound, Plus, Users } from "lucide-react";
import {
  createAgent,
  listAgents,
  resetAgentPassword,
  updateAgentEnabled,
  updateAgentStatus,
  type AgentStatus,
} from "../api/agents";
import { ApiRequestError } from "../api/client";
import { cn } from "../lib/utils";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

export function AgentsPage() {
  const queryClient = useQueryClient();
  const currentAgent = useWorkspaceStore((state) => state.currentAgent);
  const setAgentStatus = useWorkspaceStore((state) => state.setAgentStatus);
  const isAdmin = currentAgent?.role === "admin";

  const [username, setUsername] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState("agent");
  const [maxConcurrentChats, setMaxConcurrentChats] = useState(10);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [resetTargetId, setResetTargetId] = useState<string | null>(null);
  const [resetNewPassword, setResetNewPassword] = useState("");

  const { data: agents = [], isLoading } = useQuery({
    queryKey: ["agents"],
    queryFn: listAgents,
  });

  const createMutation = useMutation({
    mutationFn: () =>
      createAgent({
        username: username.trim(),
        displayName: displayName.trim(),
        email: email.trim() || undefined,
        password,
        role,
        maxConcurrentChats,
      }),
    onSuccess: () => {
      setErrorMsg(null);
      setUsername("");
      setDisplayName("");
      setEmail("");
      setPassword("");
      void queryClient.invalidateQueries({ queryKey: ["agents"] });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "创建坐席失败");
    },
  });

  const statusMutation = useMutation({
    mutationFn: ({ id, status }: { id: string; status: AgentStatus }) =>
      updateAgentStatus(id, status),
    onSuccess: (updated) => {
      setActionError(null);
      if (updated.id === currentAgent?.id) {
        setAgentStatus(updated.onlineStatus);
      }
      void queryClient.invalidateQueries({ queryKey: ["agents"] });
    },
    onError: (err) => {
      setActionError(err instanceof ApiRequestError ? err.message : "更新状态失败");
    },
  });

  const enabledMutation = useMutation({
    mutationFn: ({ id, enabled }: { id: string; enabled: boolean }) =>
      updateAgentEnabled(id, enabled),
    onSuccess: () => {
      setActionError(null);
      void queryClient.invalidateQueries({ queryKey: ["agents"] });
    },
    onError: (err) => {
      setActionError(err instanceof ApiRequestError ? err.message : "更新账号状态失败");
    },
  });

  const resetPasswordMutation = useMutation({
    mutationFn: ({ id, newPassword }: { id: string; newPassword: string }) =>
      resetAgentPassword(id, newPassword),
    onSuccess: () => {
      setActionError(null);
      setResetTargetId(null);
      setResetNewPassword("");
      setActionSuccess("密码重置成功");
      window.setTimeout(() => setActionSuccess(null), 2500);
    },
    onError: (err) => {
      setActionError(err instanceof ApiRequestError ? err.message : "重置密码失败");
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!username.trim() || !displayName.trim() || password.length < 6) {
      setErrorMsg("请填写登录账号、坐席昵称以及至少 6 位密码");
      return;
    }
    createMutation.mutate();
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-6">
      <div className={cn("grid grid-cols-1 gap-6", isAdmin && "lg:grid-cols-3")}>
        {isAdmin && (
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">新建坐席账号</h2>
            <p className="mt-1 text-xs text-slate-500">
              管理员可自主创建并分配客服坐席，坐席登录后切为「在线接待」即可自动接单。
            </p>

            <form onSubmit={handleSubmit} className="mt-4 space-y-3.5">
              <div>
                <label className="block text-xs font-medium text-slate-700">登录账号</label>
                <input
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="例如：kefu01"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">坐席昵称</label>
                <input
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  placeholder="例如：客服小脉"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">初始密码（至少 6 位）</label>
                <input
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="请输入密码"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">邮箱（可选）</label>
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="agent@company.com"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-700">角色</label>
                  <select
                    value={role}
                    onChange={(e) => setRole(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm outline-none focus:border-slate-400"
                  >
                    <option value="agent">坐席 (agent)</option>
                    <option value="admin">管理员 (admin)</option>
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700">并发上限</label>
                  <input
                    type="number"
                    min={1}
                    max={500}
                    value={maxConcurrentChats}
                    onChange={(e) => setMaxConcurrentChats(Number(e.target.value) || 10)}
                    className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                  />
                </div>
              </div>

              {errorMsg && (
                <div className="flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" />
                  <span>{errorMsg}</span>
                </div>
              )}

              <button
                type="submit"
                disabled={createMutation.isPending}
                className="inline-flex w-full items-center justify-center gap-1.5 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
              >
                <Plus className="h-4 w-4" />
                创建坐席
              </button>
            </form>
          </section>
        )}

        {/* 坐席列表 */}
        <section className={cn("rounded-xl border border-slate-200 bg-white p-5", isAdmin && "lg:col-span-2")}>
          <div className="flex items-center justify-between">
            <div>
              <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
                <Users className="h-4 w-4 text-slate-500" />
                坐席账号列表
              </h2>
              {!isAdmin && (
                <p className="mt-0.5 text-xs text-slate-400">当前为普通坐席视角，新增或停用账号需由管理员操作。</p>
              )}
            </div>
            <span className="text-xs text-slate-400">共 {agents.length} 人</span>
          </div>

          {actionError && (
            <div className="mt-3 flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">
              <AlertCircle className="h-3.5 w-3.5 shrink-0" />
              <span>{actionError}</span>
            </div>
          )}

          {actionSuccess && (
            <div className="mt-3 flex items-center gap-1.5 rounded-lg bg-emerald-50 px-3 py-2 text-xs text-emerald-700">
              <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
              <span>{actionSuccess}</span>
            </div>
          )}

          {isLoading ? (
            <p className="mt-6 text-xs text-slate-400">正在加载坐席列表...</p>
          ) : (
            <div className="mt-4 space-y-3">
              {agents.map((agent) => {
                const isCurrent = agent.id === currentAgent?.id;
                const canChangeStatus = isAdmin || isCurrent;
                const statuses: AgentStatus[] = ["online", "busy", "offline"];
                const statusLabels: Record<AgentStatus, string> = {
                  online: "在线",
                  busy: "忙碌",
                  offline: "离线",
                };

                return (
                  <div
                    key={agent.id}
                    className={cn(
                      "rounded-xl border p-4",
                      isCurrent ? "border-slate-900 bg-slate-50/70" : "border-slate-200",
                      !agent.enabled && "opacity-65",
                    )}
                  >
                    <div className="flex flex-wrap items-center justify-between gap-3">
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="text-sm font-semibold text-slate-900">
                            {agent.displayName}
                          </span>
                          <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-600">
                            {agent.username}
                          </span>
                          <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-500">
                            {agent.role === "admin" ? "管理员" : "坐席"}
                          </span>
                          {isCurrent && (
                            <span className="rounded bg-slate-900 px-2 py-0.5 text-xs text-white">
                              当前登录
                            </span>
                          )}
                          {!agent.enabled && (
                            <span className="rounded bg-rose-50 px-2 py-0.5 text-xs text-rose-700">
                              已停用
                            </span>
                          )}
                        </div>
                        <p className="mt-1 text-xs text-slate-400">
                          上限 {agent.maxConcurrentChats} 会话
                          {agent.email ? ` · ${agent.email}` : ""}
                        </p>
                      </div>

                      <div className="flex flex-wrap items-center gap-2">
                        {canChangeStatus ? (
                          <div className="flex rounded-lg border border-slate-200 bg-white p-0.5 text-xs">
                            {statuses.map((st) => (
                              <button
                                key={st}
                                type="button"
                                disabled={!agent.enabled || statusMutation.isPending}
                                onClick={() => statusMutation.mutate({ id: agent.id, status: st })}
                                className={cn(
                                  "rounded-md px-2 py-1 font-medium transition-colors disabled:opacity-40",
                                  agent.onlineStatus === st
                                    ? st === "online"
                                      ? "bg-emerald-600 text-white"
                                      : st === "busy"
                                        ? "bg-amber-500 text-white"
                                        : "bg-slate-700 text-white"
                                    : "text-slate-600 hover:bg-slate-100",
                                )}
                              >
                                {statusLabels[st]}
                              </button>
                            ))}
                          </div>
                        ) : (
                          <span className="rounded-lg border border-slate-200 px-2.5 py-1 text-xs text-slate-500">
                            {statusLabels[agent.onlineStatus]}
                          </span>
                        )}

                        {isAdmin && (
                          <button
                            type="button"
                            onClick={() => {
                              setResetTargetId(resetTargetId === agent.id ? null : agent.id);
                              setResetNewPassword("");
                            }}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50"
                          >
                            <KeyRound className="h-3.5 w-3.5" />
                            重置密码
                          </button>
                        )}

                        {isAdmin && !isCurrent && (
                          <button
                            type="button"
                            disabled={enabledMutation.isPending}
                            onClick={() =>
                              enabledMutation.mutate({ id: agent.id, enabled: !agent.enabled })
                            }
                            className={cn(
                              "rounded-lg border px-2.5 py-1.5 text-xs font-medium transition-colors disabled:opacity-50",
                              agent.enabled
                                ? "border-rose-200 text-rose-700 hover:bg-rose-50"
                                : "border-emerald-200 text-emerald-700 hover:bg-emerald-50",
                            )}
                          >
                            {agent.enabled ? "停用" : "启用"}
                          </button>
                        )}
                      </div>
                    </div>

                    {isAdmin && resetTargetId === agent.id && (
                      <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
                        <input
                          type="password"
                          value={resetNewPassword}
                          onChange={(e) => setResetNewPassword(e.target.value)}
                          placeholder="输入新密码（至少 6 位）"
                          className="min-w-[200px] flex-1 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs outline-none focus:border-slate-400"
                        />
                        <button
                          type="button"
                          disabled={resetNewPassword.length < 6 || resetPasswordMutation.isPending}
                          onClick={() =>
                            resetPasswordMutation.mutate({
                              id: agent.id,
                              newPassword: resetNewPassword,
                            })
                          }
                          className="rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-40"
                        >
                          确认重置
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setResetTargetId(null);
                            setResetNewPassword("");
                          }}
                          className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50"
                        >
                          取消
                        </button>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
