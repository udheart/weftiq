import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, ShieldCheck } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { setupInitialAdmin } from "../api/auth";
import { ApiRequestError } from "../api/client";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

/**
 * 首次私有化部署管理员初始化页面（仅在系统无任何坐席账号时可访问）。
 */
export function SetupPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const setAuthSession = useWorkspaceStore((state) => state.setAuthSession);

  const [username, setUsername] = useState("admin");
  const [displayName, setDisplayName] = useState("系统管理员");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const setupMutation = useMutation({
    mutationFn: () =>
      setupInitialAdmin({
        username: username.trim(),
        displayName: displayName.trim(),
        email: email.trim() || undefined,
        password,
      }),
    onSuccess: (session) => {
      setErrorMsg(null);
      setAuthSession(session.token, session.agent);
      queryClient.setQueryData(["auth-status"], { initialized: true });
      navigate("/inbox", { replace: true });
    },
    onError: (err) => {
      if (err instanceof ApiRequestError && err.code === "SYSTEM_ALREADY_INITIALIZED") {
        queryClient.setQueryData(["auth-status"], { initialized: true });
        navigate("/login", { replace: true });
        return;
      }
      setErrorMsg(err instanceof ApiRequestError ? err.message : "初始化管理员失败");
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!username.trim() || !displayName.trim()) {
      setErrorMsg("请填写管理员登录账号与显示昵称");
      return;
    }
    if (password.length < 6) {
      setErrorMsg("登录密码长度至少为 6 位");
      return;
    }
    if (password !== confirmPassword) {
      setErrorMsg("两次输入的密码不一致");
      return;
    }
    setupMutation.mutate();
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-7 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-slate-900 text-white">
            <ShieldCheck className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-lg font-semibold text-slate-900">织脉 · Weftiq</h1>
            <p className="text-xs text-slate-500">系统首次部署初始化</p>
          </div>
        </div>

        <p className="mt-4 rounded-lg bg-slate-50 px-3.5 py-2.5 text-xs leading-5 text-slate-600">
          当前数据库尚未创建任何账号。请设置首位超级管理员账号，创建完成后将自动登录工作台，随后即可配置接入渠道并创建客服坐席。
        </p>

        <form onSubmit={handleSubmit} className="mt-5 space-y-3.5">
          <div>
            <label className="block text-xs font-medium text-slate-700">管理员账号</label>
            <input
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="例如：admin"
              autoComplete="username"
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">管理员昵称</label>
            <input
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              placeholder="例如：系统管理员"
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">邮箱（可选）</label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@company.com"
              autoComplete="email"
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">登录密码（至少 6 位）</label>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="请设置高强度密码"
              autoComplete="new-password"
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">确认登录密码</label>
            <input
              type="password"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              placeholder="请再次输入密码"
              autoComplete="new-password"
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          {errorMsg && (
            <div className="flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">
              <AlertCircle className="h-3.5 w-3.5 shrink-0" />
              <span>{errorMsg}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={setupMutation.isPending}
            className="mt-2 inline-flex w-full items-center justify-center rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
          >
            {setupMutation.isPending ? "正在初始化..." : "创建管理员并进入工作台"}
          </button>
        </form>
      </div>
    </div>
  );
}
