import { useState, type FormEvent } from "react";
import { useMutation } from "@tanstack/react-query";
import { AlertCircle, Lock } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { loginWithPassword } from "../api/auth";
import { ApiRequestError } from "../api/client";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

/**
 * 坐席与管理员登录页面。
 */
export function LoginPage() {
  const navigate = useNavigate();
  const setAuthSession = useWorkspaceStore((state) => state.setAuthSession);
  const authNotice = useWorkspaceStore((state) => state.authNotice);
  const clearAuthNotice = useWorkspaceStore((state) => state.clearAuthNotice);

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const loginMutation = useMutation({
    mutationFn: () =>
      loginWithPassword({
        username: username.trim(),
        password,
      }),
    onSuccess: (session) => {
      setErrorMsg(null);
      setAuthSession(session.token, session.agent);
      navigate("/inbox", { replace: true });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "登录失败，请稍后重试");
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    clearAuthNotice();
    if (!username.trim() || !password) {
      setErrorMsg("请输入登录账号和密码");
      return;
    }
    loginMutation.mutate();
  };

  const displayError = errorMsg ?? authNotice;

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-sm rounded-2xl border border-slate-200 bg-white p-7 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-slate-900 text-white">
            <Lock className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-lg font-semibold text-slate-900">织脉 · Weftiq</h1>
            <p className="text-xs text-slate-500">全渠道坐席工作台登录</p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="mt-6 space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700">登录账号</label>
            <input
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="请输入账号"
              autoComplete="username"
              autoFocus
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">登录密码</label>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="请输入密码"
              autoComplete="current-password"
              className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
            />
          </div>

          {displayError && (
            <div className="flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">
              <AlertCircle className="h-3.5 w-3.5 shrink-0" />
              <span>{displayError}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={loginMutation.isPending}
            className="inline-flex w-full items-center justify-center rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
          >
            {loginMutation.isPending ? "正在登录..." : "登录工作台"}
          </button>
        </form>
      </div>
    </div>
  );
}
