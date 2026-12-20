import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, Check, Copy, ExternalLink, Plus, Radio } from "lucide-react";
import { createChannel, listChannels } from "../api/channels";
import { ApiRequestError } from "../api/client";
import { cn } from "../lib/utils";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

const CHANNEL_TYPE_OPTIONS = [
  { value: "web_widget", label: "网站客服 (web_widget)" },
  { value: "webhook", label: "开放 Webhook (webhook)" },
];

const AI_MODE_OPTIONS = [
  { value: "copilot", label: "坐席 AI 辅助 (copilot)" },
  { value: "auto_reply", label: "AI 自动回复优先 (auto_reply)" },
  { value: "off", label: "关闭 AI (off)" },
];

export function ChannelsPage() {
  const queryClient = useQueryClient();
  const currentAgent = useWorkspaceStore((state) => state.currentAgent);
  const isAdmin = currentAgent?.role === "admin";
  const [name, setName] = useState("官网在线客服");
  const [channelType, setChannelType] = useState("web_widget");
  const [channelKey, setChannelKey] = useState("demo_web");
  const [aiMode, setAiMode] = useState("copilot");
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  const { data: channels = [], isLoading } = useQuery({
    queryKey: ["channels"],
    queryFn: listChannels,
  });

  const createMutation = useMutation({
    mutationFn: () =>
      createChannel({
        name: name.trim(),
        channelType,
        channelKey: channelKey.trim(),
        aiMode,
        config: { welcome: "您好，欢迎咨询织脉客服，请问有什么可以帮您？" },
      }),
    onSuccess: () => {
      setErrorMsg(null);
      setName("");
      setChannelKey("");
      void queryClient.invalidateQueries({ queryKey: ["channels"] });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "创建渠道失败");
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!name.trim() || !channelKey.trim()) {
      setErrorMsg("请填写渠道名称与渠道标识");
      return;
    }
    createMutation.mutate();
  };

  const copyEmbedCode = async (key: string) => {
    const snippet = `<script src="${window.location.origin}/weftiq-widget.iife.js"></script>\n<script>WeftiqWidget.init({ channelKey: "${key}", serverUrl: "${window.location.origin}" });</script>`;
    try {
      await navigator.clipboard.writeText(snippet);
      setCopiedKey(key);
      window.setTimeout(() => setCopiedKey(null), 2000);
    } catch {
      // 剪贴板不可用时静默忽略
    }
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-6">
      <div className={cn("grid grid-cols-1 gap-6", isAdmin && "lg:grid-cols-3")}>
        {isAdmin && (
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">新建接入渠道</h2>
            <p className="mt-1 text-xs text-slate-500">
              社区版支持多站点网站客服浮窗与开放 Webhook 渠道接入。
            </p>

            <form onSubmit={handleSubmit} className="mt-4 space-y-3.5">
              <div>
                <label className="block text-xs font-medium text-slate-700">渠道名称</label>
                <input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="例如：官网在线客服"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">渠道类型</label>
                <select
                  value={channelType}
                  onChange={(e) => setChannelType(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm outline-none focus:border-slate-400"
                >
                  {CHANNEL_TYPE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">渠道标识 (channelKey)</label>
                <input
                  value={channelKey}
                  onChange={(e) => setChannelKey(e.target.value)}
                  placeholder="例如：demo_web"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">AI 协同策略</label>
                <select
                  value={aiMode}
                  onChange={(e) => setAiMode(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm outline-none focus:border-slate-400"
                >
                  {AI_MODE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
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
                创建渠道
              </button>
            </form>
          </section>
        )}

        {/* 已配置渠道列表 */}
        <section className={cn("rounded-xl border border-slate-200 bg-white p-5", isAdmin && "lg:col-span-2")}>
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-base font-semibold text-slate-900">已配置渠道实例</h2>
              {!isAdmin && (
                <p className="mt-0.5 text-xs text-slate-400">当前为普通坐席视角，新增渠道需由管理员操作。</p>
              )}
            </div>
            <span className="text-xs text-slate-400">共 {channels.length} 个</span>
          </div>

          {isLoading ? (
            <p className="mt-6 text-xs text-slate-400">正在加载渠道...</p>
          ) : channels.length === 0 ? (
            <p className="mt-6 text-sm text-slate-500">
              暂未配置任何渠道，请在左侧创建一个 `web_widget` 渠道（例如标识 `demo_web`）。
            </p>
          ) : (
            <div className="mt-4 space-y-3">
              {channels.map((ch) => (
                <div
                  key={ch.id}
                  className="rounded-xl border border-slate-200 p-4 transition-colors hover:border-slate-300"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <Radio className="h-4 w-4 text-emerald-600" />
                      <span className="text-sm font-semibold text-slate-900">{ch.name}</span>
                      <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-600">
                        {ch.channelType}
                      </span>
                    </div>
                    <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-700">
                      {ch.enabled ? "已启用" : "已停用"}
                    </span>
                  </div>

                  <div className="mt-2 flex flex-wrap items-center gap-4 text-xs text-slate-500">
                    <span>
                      标识：<code className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-800">{ch.channelKey}</code>
                    </span>
                    <span>AI 模式：{ch.aiMode}</span>
                  </div>

                  {ch.channelType === "web_widget" && (
                    <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
                      <button
                        type="button"
                        onClick={() => void copyEmbedCode(ch.channelKey)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        {copiedKey === ch.channelKey ? (
                          <>
                            <Check className="h-3.5 w-3.5 text-emerald-600" />
                            已复制嵌入代码
                          </>
                        ) : (
                          <>
                            <Copy className="h-3.5 w-3.5" />
                            复制官网嵌入代码
                          </>
                        )}
                      </button>
                      <a
                        href={`http://${window.location.hostname}:5174/?channelKey=${encodeURIComponent(ch.channelKey)}`}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <ExternalLink className="h-3.5 w-3.5" />
                        打开本地访客端预览
                      </a>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
