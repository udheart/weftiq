import { useMemo, useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { WeftiqChannelTypeDefinition, WeftiqPluginRegistry } from "@weftiq/plugin-api";
import { AlertCircle, Check, Copy, ExternalLink, Pencil, Plus, Radio } from "lucide-react";
import { createChannel, listChannels, updateChannel, type ChannelView } from "../api/channels";
import { ApiRequestError } from "../api/client";
import { cn } from "../lib/utils";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

const BUILTIN_CHANNEL_TYPE_OPTIONS = [
  { value: "web_widget", label: "网站客服 (web_widget)" },
  { value: "webhook", label: "开放 Webhook (webhook)" },
];

const AI_MODE_OPTIONS = [
  { value: "copilot", label: "坐席 AI 辅助 (copilot)" },
  { value: "auto_reply", label: "AI 自动回复优先 (auto_reply)" },
  { value: "off", label: "关闭 AI (off)" },
];

export function ChannelsPage({ registry }: { registry?: WeftiqPluginRegistry }) {
  const queryClient = useQueryClient();
  const currentAgent = useWorkspaceStore((state) => state.currentAgent);
  const isAdmin = currentAgent?.role === "admin";
  const pluginChannelMap = useMemo(() => {
    const map = new Map<string, WeftiqChannelTypeDefinition>();
    for (const def of registry?.channelTypes ?? []) {
      map.set(def.type, def);
    }
    return map;
  }, [registry]);
  const channelTypeOptions = useMemo(
    () => [
      ...BUILTIN_CHANNEL_TYPE_OPTIONS,
      ...(registry?.channelTypes ?? []).map((def) => ({
        value: def.type,
        label: def.label,
      })),
    ],
    [registry],
  );
  const [name, setName] = useState("官网在线客服");
  const [channelType, setChannelType] = useState("web_widget");
  const [channelKey, setChannelKey] = useState("demo_web");
  const [aiMode, setAiMode] = useState("copilot");
  const [callbackUrl, setCallbackUrl] = useState("");
  const [webhookSecret, setWebhookSecret] = useState("");
  const [pluginConfig, setPluginConfig] = useState<Record<string, unknown>>({});
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState("");
  const [editAiMode, setEditAiMode] = useState("copilot");
  const [editWelcome, setEditWelcome] = useState("");
  const [editCallbackUrl, setEditCallbackUrl] = useState("");
  const [editWebhookSecret, setEditWebhookSecret] = useState("");
  const [editPluginConfig, setEditPluginConfig] = useState<Record<string, unknown>>({});

  const selectedPluginChannel = pluginChannelMap.get(channelType);

  const handleChannelTypeChange = (nextType: string) => {
    setChannelType(nextType);
    const pluginDef = pluginChannelMap.get(nextType);
    setPluginConfig(pluginDef?.defaultConfig ? { ...pluginDef.defaultConfig } : {});
  };

  const { data: channels = [], isLoading } = useQuery({
    queryKey: ["channels"],
    queryFn: listChannels,
  });

  const createMutation = useMutation({
    mutationFn: () => {
      const config: Record<string, unknown> = selectedPluginChannel
        ? pluginConfig
        : channelType === "webhook"
          ? {
              ...(callbackUrl.trim() ? { callbackUrl: callbackUrl.trim() } : {}),
              ...(webhookSecret.trim() ? { webhookSecret: webhookSecret.trim() } : {}),
            }
          : { welcome: "您好，欢迎咨询织脉客服，请问有什么可以帮您？" };
      return createChannel({
        name: name.trim(),
        channelType,
        channelKey: channelKey.trim(),
        aiMode,
        config,
      });
    },
    onSuccess: () => {
      setErrorMsg(null);
      setName("");
      setChannelKey("");
      setCallbackUrl("");
      setWebhookSecret("");
      setPluginConfig(selectedPluginChannel?.defaultConfig ? { ...selectedPluginChannel.defaultConfig } : {});
      void queryClient.invalidateQueries({ queryKey: ["channels"] });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "创建渠道失败");
    },
  });

  const updateMutation = useMutation({
    mutationFn: ({
      id,
      payload,
    }: {
      id: string;
      payload: { name?: string; aiMode?: string; config?: Record<string, unknown>; enabled?: boolean };
    }) => updateChannel(id, payload),
    onSuccess: () => {
      setActionError(null);
      setEditingId(null);
      void queryClient.invalidateQueries({ queryKey: ["channels"] });
    },
    onError: (err) => {
      setActionError(err instanceof ApiRequestError ? err.message : "更新渠道失败");
    },
  });

  const startEdit = (ch: ChannelView) => {
    if (editingId === ch.id) {
      setEditingId(null);
      return;
    }
    setEditingId(ch.id);
    setEditName(ch.name);
    setEditAiMode(ch.aiMode);
    setEditWelcome(typeof ch.config?.welcome === "string" ? ch.config.welcome : "");
    setEditCallbackUrl(typeof ch.config?.callbackUrl === "string" ? ch.config.callbackUrl : "");
    setEditWebhookSecret(typeof ch.config?.webhookSecret === "string" ? ch.config.webhookSecret : "");
    setEditPluginConfig(ch.config ? { ...ch.config } : {});
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!name.trim() || !channelKey.trim()) {
      setErrorMsg("请填写渠道名称与渠道标识");
      return;
    }
    createMutation.mutate();
  };

  const copyText = async (tag: string, text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedKey(tag);
      window.setTimeout(() => setCopiedKey(null), 2000);
    } catch {
      // 剪贴板不可用时静默忽略
    }
  };

  const copyEmbedCode = async (key: string) => {
    const snippet = `<script src="${window.location.origin}/weftiq-widget.iife.js"></script>\n<script>WeftiqWidget.init({ channelKey: "${key}", serverUrl: "${window.location.origin}" });</script>`;
    await copyText(key, snippet);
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
                  onChange={(e) => handleChannelTypeChange(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm outline-none focus:border-slate-400"
                >
                  {channelTypeOptions.map((opt) => (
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

              {selectedPluginChannel?.configForm && (() => {
                const PluginConfigForm = selectedPluginChannel.configForm;
                return (
                  <PluginConfigForm
                    mode="create"
                    channelKey={channelKey}
                    config={pluginConfig}
                    onChange={setPluginConfig}
                  />
                );
              })()}

              {channelType === "webhook" && (
                <>
                  <div>
                    <label className="block text-xs font-medium text-slate-700">出站回调地址 (callbackUrl)</label>
                    <input
                      value={callbackUrl}
                      onChange={(e) => setCallbackUrl(e.target.value)}
                      placeholder="https://your-app.com/weftiq/callback"
                      className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700">签名密钥 (webhookSecret，可选)</label>
                    <input
                      type="password"
                      value={webhookSecret}
                      onChange={(e) => setWebhookSecret(e.target.value)}
                      placeholder="用于 X-Weftiq-Signature 双向验签"
                      className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                    />
                  </div>
                </>
              )}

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

          {actionError && (
            <div className="mt-3 flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">
              <AlertCircle className="h-3.5 w-3.5 shrink-0" />
              <span>{actionError}</span>
            </div>
          )}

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
                      <Radio className={cn("h-4 w-4", ch.enabled ? "text-emerald-600" : "text-slate-400")} />
                      <span className="text-sm font-semibold text-slate-900">{ch.name}</span>
                      <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-600">
                        {ch.channelType}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <span
                        className={cn(
                          "rounded-full px-2.5 py-0.5 text-xs font-medium",
                          ch.enabled
                            ? "bg-emerald-50 text-emerald-700"
                            : "bg-slate-100 text-slate-500",
                        )}
                      >
                        {ch.enabled ? "已启用" : "已停用"}
                      </span>
                      {isAdmin && (
                        <>
                          <button
                            type="button"
                            onClick={() => startEdit(ch)}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2 py-1 text-xs font-medium text-slate-600 hover:bg-slate-50"
                          >
                            <Pencil className="h-3 w-3" />
                            编辑
                          </button>
                          <button
                            type="button"
                            disabled={updateMutation.isPending}
                            onClick={() =>
                              updateMutation.mutate({ id: ch.id, payload: { enabled: !ch.enabled } })
                            }
                            className={cn(
                              "rounded-lg border px-2 py-1 text-xs font-medium disabled:opacity-50",
                              ch.enabled
                                ? "border-rose-200 text-rose-700 hover:bg-rose-50"
                                : "border-emerald-200 text-emerald-700 hover:bg-emerald-50",
                            )}
                          >
                            {ch.enabled ? "停用" : "启用"}
                          </button>
                        </>
                      )}
                    </div>
                  </div>

                  {isAdmin && editingId === ch.id && (
                    <div className="mt-3 space-y-2.5 rounded-lg border border-slate-100 bg-slate-50/70 p-3">
                      <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                        <div>
                          <label className="block text-[11px] font-medium text-slate-600">渠道名称</label>
                          <input
                            value={editName}
                            onChange={(e) => setEditName(e.target.value)}
                            className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                          />
                        </div>
                        <div>
                          <label className="block text-[11px] font-medium text-slate-600">AI 协同策略</label>
                          <select
                            value={editAiMode}
                            onChange={(e) => setEditAiMode(e.target.value)}
                            className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                          >
                            {AI_MODE_OPTIONS.map((opt) => (
                              <option key={opt.value} value={opt.value}>
                                {opt.label}
                              </option>
                            ))}
                          </select>
                        </div>
                      </div>
                      {(() => {
                        const pluginDef = pluginChannelMap.get(ch.channelType);
                        if (pluginDef?.configForm) {
                          const EditPluginForm = pluginDef.configForm;
                          return (
                            <EditPluginForm
                              mode="edit"
                              channelKey={ch.channelKey}
                              config={editPluginConfig}
                              onChange={setEditPluginConfig}
                            />
                          );
                        }
                        if (ch.channelType === "webhook") {
                          return (
                            <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                              <div>
                                <label className="block text-[11px] font-medium text-slate-600">出站回调地址</label>
                                <input
                                  value={editCallbackUrl}
                                  onChange={(e) => setEditCallbackUrl(e.target.value)}
                                  placeholder="https://your-app.com/weftiq/callback"
                                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                                />
                              </div>
                              <div>
                                <label className="block text-[11px] font-medium text-slate-600">签名密钥 (webhookSecret)</label>
                                <input
                                  type="password"
                                  value={editWebhookSecret}
                                  onChange={(e) => setEditWebhookSecret(e.target.value)}
                                  placeholder="留空则不校验签名"
                                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                                />
                              </div>
                            </div>
                          );
                        }
                        return (
                          <div>
                            <label className="block text-[11px] font-medium text-slate-600">访客端欢迎语</label>
                            <input
                              value={editWelcome}
                              onChange={(e) => setEditWelcome(e.target.value)}
                              placeholder="您好，欢迎咨询织脉客服，请问有什么可以帮您？"
                              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                            />
                          </div>
                        );
                      })()}
                      <div className="flex justify-end gap-2">
                        <button
                          type="button"
                          onClick={() => setEditingId(null)}
                          className="rounded-lg border border-slate-200 bg-white px-3 py-1 text-xs font-medium text-slate-600 hover:bg-slate-50"
                        >
                          取消
                        </button>
                        <button
                          type="button"
                          disabled={!editName.trim() || updateMutation.isPending}
                          onClick={() =>
                            updateMutation.mutate({
                              id: ch.id,
                              payload: {
                                name: editName.trim(),
                                aiMode: editAiMode,
                                config: pluginChannelMap.has(ch.channelType)
                                  ? editPluginConfig
                                  : ch.channelType === "webhook"
                                    ? {
                                        callbackUrl: editCallbackUrl.trim(),
                                        webhookSecret: editWebhookSecret.trim(),
                                      }
                                    : { welcome: editWelcome.trim() },
                              },
                            })
                          }
                          className="rounded-lg bg-slate-900 px-3 py-1 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-40"
                        >
                          保存修改
                        </button>
                      </div>
                    </div>
                  )}

                  <div className="mt-2 flex flex-wrap items-center gap-4 text-xs text-slate-500">
                    <span>
                      标识：<code className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-800">{ch.channelKey}</code>
                    </span>
                    <span>AI 模式：{ch.aiMode}</span>
                  </div>

                  {ch.channelType === "webhook" && (
                    <div className="mt-3 space-y-2 border-t border-slate-100 pt-3 text-xs text-slate-600">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="truncate">
                          入站接口：
                          <code className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-800">
                            POST {window.location.origin}/api/v1/webhooks/{ch.channelKey}/inbound
                          </code>
                        </span>
                        <button
                          type="button"
                          onClick={() =>
                            void copyText(
                              `wh_${ch.channelKey}`,
                              `${window.location.origin}/api/v1/webhooks/${ch.channelKey}/inbound`,
                            )
                          }
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                        >
                          {copiedKey === `wh_${ch.channelKey}` ? (
                            <>
                              <Check className="h-3.5 w-3.5 text-emerald-600" />
                              已复制地址
                            </>
                          ) : (
                            <>
                              <Copy className="h-3.5 w-3.5" />
                              复制入站地址
                            </>
                          )}
                        </button>
                      </div>
                      <div className="text-[11px] text-slate-400">
                        出站回调：
                        {typeof ch.config?.callbackUrl === "string" && ch.config.callbackUrl
                          ? ch.config.callbackUrl
                          : "未配置"}
                        {" · "}
                        HMAC 签名：
                        {typeof ch.config?.webhookSecret === "string" && ch.config.webhookSecret
                          ? "已开启 (X-Weftiq-Signature)"
                          : "未配置"}
                      </div>
                    </div>
                  )}

                  {(() => {
                    const pluginDef = pluginChannelMap.get(ch.channelType);
                    if (!pluginDef?.cardExtra) return null;
                    const CardExtra = pluginDef.cardExtra;
                    return (
                      <div className="mt-3 border-t border-slate-100 pt-3">
                        <CardExtra channelKey={ch.channelKey} config={ch.config ?? {}} />
                      </div>
                    );
                  })()}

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
