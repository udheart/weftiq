import { useEffect, useMemo, useRef, useState, type KeyboardEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { WeftiqPluginRegistry } from "@weftiq/plugin-api";
import {
  AlertCircle,
  Bot,
  Check,
  CheckCircle2,
  Clock,
  Inbox,
  MessageSquare,
  Send,
  UserCheck,
} from "lucide-react";
import { Link } from "react-router-dom";
import { updateAiAdoption } from "../api/ai";
import { ApiRequestError } from "../api/client";
import {
  assignConversation,
  listConversationMessages,
  listConversations,
  markConversationRead,
  resolveConversation,
  sendAgentMessage,
  type ConversationItemView,
} from "../api/conversations";
import { AiCopilotPanel } from "../components/AiCopilotPanel";
import { cn } from "../lib/utils";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

type FilterTab = "all" | "mine" | "queued" | "bot" | "resolved";

const CHANNEL_LABELS: Record<string, string> = {
  web_widget: "网站客服",
  webhook: "开放 Webhook",
  wechat_mp: "微信公众号",
  wecom_kf: "微信客服",
  wechat_miniapp: "微信小程序",
  douyin: "抖音",
  xiaohongshu: "小红书",
};

const STATUS_META: Record<string, { label: string; badgeClass: string }> = {
  open: { label: "接待中", badgeClass: "bg-emerald-50 text-emerald-700 border-emerald-200" },
  queued: { label: "排队中", badgeClass: "bg-amber-50 text-amber-700 border-amber-200" },
  bot: { label: "AI 接待", badgeClass: "bg-sky-50 text-sky-700 border-sky-200" },
  resolved: { label: "已解决", badgeClass: "bg-slate-100 text-slate-600 border-slate-200" },
  closed: { label: "已关闭", badgeClass: "bg-slate-100 text-slate-500 border-slate-200" },
};

function formatTime(value: string | null): string {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit" });
}

function createClientMsgId(): string {
  return `ag-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
}

export function InboxPage({ registry }: { registry: WeftiqPluginRegistry }) {
  const queryClient = useQueryClient();
  const currentAgentId = useWorkspaceStore((state) => state.currentAgent?.id ?? null);
  const activeConversationId = useWorkspaceStore((state) => state.activeConversationId);
  const setActiveConversationId = useWorkspaceStore((state) => state.setActiveConversationId);
  const messagesByConversation = useWorkspaceStore((state) => state.messagesByConversation);
  const setConversationMessages = useWorkspaceStore((state) => state.setConversationMessages);
  const upsertMessage = useWorkspaceStore((state) => state.upsertMessage);

  const [filterTab, setFilterTab] = useState<FilterTab>("all");
  const [draft, setDraft] = useState("");
  const [sendError, setSendError] = useState<string | null>(null);
  const bottomRef = useRef<HTMLDivElement | null>(null);
  const adoptedRef = useRef<{ interactionId: string; originalText: string } | null>(null);

  const { data: conversations = [], isLoading: loadingList } = useQuery({
    queryKey: ["conversations"],
    queryFn: () => listConversations({ limit: 80 }),
    refetchInterval: 15_000,
  });

  const filteredConversations = useMemo(() => {
    return conversations.filter((item) => {
      if (filterTab === "mine") {
        return item.assigneeAgentId === currentAgentId && item.status !== "resolved" && item.status !== "closed";
      }
      if (filterTab === "queued") {
        return item.status === "queued";
      }
      if (filterTab === "bot") {
        return item.status === "bot";
      }
      if (filterTab === "resolved") {
        return item.status === "resolved" || item.status === "closed";
      }
      return true;
    });
  }, [conversations, currentAgentId, filterTab]);

  const activeConversation: ConversationItemView | null = useMemo(
    () => conversations.find((c) => c.id === activeConversationId) ?? null,
    [conversations, activeConversationId],
  );

  // 自动选中第一条会话
  useEffect(() => {
    if (!activeConversationId && filteredConversations.length > 0) {
      setActiveConversationId(filteredConversations[0].id);
    }
  }, [activeConversationId, filteredConversations, setActiveConversationId]);

  // 切换会话时加载历史消息并清除未读数
  useEffect(() => {
    adoptedRef.current = null;
    if (!activeConversationId) return;
    let cancelled = false;
    setSendError(null);

    void listConversationMessages(activeConversationId)
      .then((msgs) => {
        if (!cancelled) {
          setConversationMessages(activeConversationId, msgs);
        }
      })
      .catch(() => {
        // 忽略切换期间的取消或临时网络错误
      });

    return () => {
      cancelled = true;
    };
  }, [activeConversationId, setConversationMessages]);

  useEffect(() => {
    if (!activeConversation || activeConversation.unreadAgentCount <= 0) return;
    void markConversationRead(activeConversation.id)
      .then(() => queryClient.invalidateQueries({ queryKey: ["conversations"] }))
      .catch(() => {});
  }, [activeConversation?.id, activeConversation?.unreadAgentCount, queryClient]);

  const activeMessages = activeConversationId
    ? (messagesByConversation[activeConversationId] ?? [])
    : [];

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [activeConversationId, activeMessages.length]);

  const sendMutation = useMutation({
    mutationFn: (content: string) => {
      if (!activeConversationId || !currentAgentId) {
        throw new Error("请先登录坐席账号");
      }
      return sendAgentMessage(activeConversationId, {
        clientMsgId: createClientMsgId(),
        content,
      });
    },
    onSuccess: (sent, submittedContent) => {
      setDraft("");
      setSendError(null);
      upsertMessage(sent);
      const adopted = adoptedRef.current;
      if (adopted) {
        adoptedRef.current = null;
        const status = submittedContent.trim() === adopted.originalText.trim() ? "adopted" : "edited";
        void updateAiAdoption(adopted.interactionId, {
          adoptionStatus: status,
          replyMessageId: sent.id,
        })
          .then(() => queryClient.invalidateQueries({ queryKey: ["ai-interactions", activeConversationId] }))
          .catch(() => {});
      }
      void queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
    onError: (err) => {
      setSendError(err instanceof ApiRequestError ? err.message : err instanceof Error ? err.message : "发送失败");
    },
  });

  const assignMutation = useMutation({
    mutationFn: (conversationId: string) => {
      if (!currentAgentId) {
        throw new Error("请先登录坐席账号");
      }
      return assignConversation(conversationId);
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });

  const resolveMutation = useMutation({
    mutationFn: (conversationId: string) => resolveConversation(conversationId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });

  const handleSend = () => {
    const trimmed = draft.trim();
    if (!trimmed || sendMutation.isPending) return;
    sendMutation.mutate(trimmed);
  };

  const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === "Enter" && !event.shiftKey) {
      event.preventDefault();
      handleSend();
    }
  };

  const isClosed =
    activeConversation?.status === "resolved" || activeConversation?.status === "closed";

  const queuedCount = conversations.filter((c) => c.status === "queued").length;
  const botCount = conversations.filter((c) => c.status === "bot").length;

  const tabs: { id: FilterTab; label: string; count?: number }[] = [
    { id: "all", label: "全部", count: conversations.length },
    { id: "mine", label: "我的" },
    { id: "queued", label: "排队", count: queuedCount },
    { id: "bot", label: "AI", count: botCount },
    { id: "resolved", label: "已解决" },
  ];

  return (
    <div className="grid h-[calc(100vh-57px)] grid-cols-12 overflow-hidden bg-slate-50">
      {/* 左栏：会话列表 */}
      <section className="col-span-12 flex flex-col border-r border-slate-200 bg-white md:col-span-4 lg:col-span-3">
        <div className="border-b border-slate-100 p-3">
          <div className="grid grid-cols-5 gap-1 rounded-lg bg-slate-100 p-1 text-xs">
            {tabs.map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setFilterTab(tab.id)}
                className={cn(
                  "flex items-center justify-center gap-1 rounded-md py-1.5 font-medium transition-colors",
                  filterTab === tab.id
                    ? "bg-white text-slate-900 shadow-xs"
                    : "text-slate-600 hover:text-slate-900",
                )}
              >
                <span>{tab.label}</span>
                {tab.count !== undefined && tab.count > 0 && (
                  <span
                    className={cn(
                      "rounded-full px-1.5 text-[10px]",
                      tab.id === "queued"
                        ? "bg-amber-100 text-amber-800"
                        : "bg-slate-200/80 text-slate-700",
                    )}
                  >
                    {tab.count}
                  </span>
                )}
              </button>
            ))}
          </div>
        </div>

        <div className="flex-1 overflow-y-auto divide-y divide-slate-100">
          {loadingList ? (
            <div className="p-6 text-center text-xs text-slate-400">正在加载会话...</div>
          ) : filteredConversations.length === 0 ? (
            <div className="flex flex-col items-center justify-center px-6 py-14 text-center">
              <Inbox className="h-8 w-8 text-slate-300" />
              <p className="mt-3 text-sm font-medium text-slate-600">暂无匹配会话</p>
              <p className="mt-1 text-xs leading-relaxed text-slate-400">
                请先在「渠道接入」创建网站渠道，然后打开访客端浮窗发送一条测试消息。
              </p>
              <div className="mt-4 flex gap-2">
                <Link
                  to="/channels"
                  className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  配置渠道
                </Link>
                <Link
                  to="/agents"
                  className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  管理坐席
                </Link>
              </div>
            </div>
          ) : (
            filteredConversations.map((conv) => {
              const statusMeta = STATUS_META[conv.status] ?? {
                label: conv.status,
                badgeClass: "bg-slate-100 text-slate-600 border-slate-200",
              };
              const isSelected = conv.id === activeConversationId;
              const visitorInitial = (conv.visitorName ?? "访").slice(0, 1);

              return (
                <button
                  key={conv.id}
                  type="button"
                  onClick={() => setActiveConversationId(conv.id)}
                  className={cn(
                    "flex w-full items-start gap-3 px-4 py-3.5 text-left transition-colors",
                    isSelected ? "bg-slate-100/90" : "hover:bg-slate-50",
                  )}
                >
                  <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-900 text-xs font-semibold text-white">
                    {visitorInitial}
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-sm font-semibold text-slate-900">
                        {conv.visitorName ?? `访客 #${conv.visitorId.slice(-4)}`}
                      </span>
                      <span className="shrink-0 text-[11px] text-slate-400">
                        {formatTime(conv.lastMessageAt ?? conv.createdAt)}
                      </span>
                    </div>
                    <div className="mt-1 flex items-center justify-between gap-2">
                      <p className="truncate text-xs text-slate-500">
                        {conv.lastMessagePreview || "（新会话）"}
                      </p>
                      {conv.unreadAgentCount > 0 && (
                        <span className="inline-flex h-4 min-w-4 shrink-0 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-semibold text-white">
                          {conv.unreadAgentCount}
                        </span>
                      )}
                    </div>
                    <div className="mt-1.5 flex items-center gap-1.5">
                      <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] text-slate-600">
                        {CHANNEL_LABELS[conv.channelType ?? ""] ?? conv.channelName ?? "未知渠道"}
                      </span>
                      <span
                        className={cn(
                          "rounded border px-1.5 py-0.5 text-[10px]",
                          statusMeta.badgeClass,
                        )}
                      >
                        {statusMeta.label}
                      </span>
                    </div>
                  </div>
                </button>
              );
            })
          )}
        </div>
      </section>

      {/* 中栏：实时聊天主区 */}
      <section className="col-span-12 flex flex-col bg-slate-50/70 md:col-span-8 lg:col-span-6">
        {!activeConversation ? (
          <div className="flex flex-1 flex-col items-center justify-center p-8 text-center">
            <MessageSquare className="h-10 w-10 text-slate-300" />
            <p className="mt-3 text-sm font-medium text-slate-600">请选择左侧会话开始实时接待</p>
            <p className="mt-1 text-xs text-slate-400">
              访客发送的新消息将通过 WebSocket 实时推送到坐席工作台
            </p>
          </div>
        ) : (
          <>
            {/* 会话顶部操作条 */}
            <div className="flex items-center justify-between border-b border-slate-200 bg-white px-5 py-3">
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-sm font-semibold text-slate-900">
                    {activeConversation.visitorName ?? `访客 #${activeConversation.visitorId.slice(-4)}`}
                  </h2>
                  <span className="rounded bg-slate-100 px-2 py-0.5 text-[11px] text-slate-600">
                    {activeConversation.channelName ??
                      CHANNEL_LABELS[activeConversation.channelType ?? ""] ??
                      "渠道"}
                  </span>
                </div>
                <p className="mt-0.5 text-[11px] text-slate-400">
                  会话编号：{activeConversation.id}
                </p>
              </div>
              <div className="flex items-center gap-2">
                {!isClosed && activeConversation.assigneeAgentId !== currentAgentId && (
                  <button
                    type="button"
                    disabled={!currentAgentId || assignMutation.isPending}
                    onClick={() => assignMutation.mutate(activeConversation.id)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <UserCheck className="h-3.5 w-3.5" />
                    {activeConversation.status === "bot" ? "接管会话" : "认领会话"}
                  </button>
                )}
                {!isClosed && (
                  <button
                    type="button"
                    disabled={resolveMutation.isPending}
                    onClick={() => resolveMutation.mutate(activeConversation.id)}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-emerald-700 disabled:opacity-50"
                  >
                    <CheckCircle2 className="h-3.5 w-3.5" />
                    标记解决
                  </button>
                )}
              </div>
            </div>

            {/* AI 自动接待提示条 */}
            {activeConversation.status === "bot" && (
              <div className="flex items-center gap-2 border-b border-sky-100 bg-sky-50 px-5 py-2 text-xs text-sky-800">
                <Bot className="h-3.5 w-3.5 shrink-0" />
                <span>当前由 AI 自动接待中，点击右上角「接管会话」或直接发送消息即可随时切回人工接待。</span>
              </div>
            )}

            {/* 平台 48h 回复窗口提示条（微信/抖音/小红书渠道自动生效） */}
            {(activeConversation.replyDeadlineAt || activeConversation.replyQuotaRemaining !== null) && (
              <div className="flex items-center gap-2 border-b border-amber-100 bg-amber-50 px-5 py-2 text-xs text-amber-800">
                <Clock className="h-3.5 w-3.5 shrink-0" />
                <span>
                  平台回复窗口截止：
                  {activeConversation.replyDeadlineAt
                    ? new Date(activeConversation.replyDeadlineAt).toLocaleString("zh-CN")
                    : "无限制"}
                  {activeConversation.replyQuotaRemaining !== null
                    ? `（剩余可发 ${activeConversation.replyQuotaRemaining} 条）`
                    : ""}
                </span>
              </div>
            )}

            {/* 消息时间线 */}
            <div className="flex-1 space-y-3 overflow-y-auto px-5 py-4">
              {activeMessages.length === 0 ? (
                <div className="py-10 text-center text-xs text-slate-400">暂无消息记录</div>
              ) : (
                activeMessages.map((msg) => {
                  const isAi = msg.senderType === "ai";
                  const isAgentSide = msg.senderType === "agent" || isAi;
                  return (
                    <div
                      key={msg.id}
                      className={cn("flex flex-col", isAgentSide ? "items-end" : "items-start")}
                    >
                      {isAi && (
                        <span className="mb-1 inline-flex items-center gap-1 px-1 text-[10px] font-medium text-indigo-600">
                          <Bot className="h-3 w-3" />
                          AI 自动回复
                        </span>
                      )}
                      <div
                        className={cn(
                          "max-w-[78%] rounded-2xl px-4 py-2.5 text-sm leading-relaxed whitespace-pre-wrap break-words shadow-2xs",
                          isAi
                            ? "rounded-br-sm border border-indigo-200 bg-indigo-50 text-slate-800"
                            : isAgentSide
                              ? "rounded-br-sm bg-slate-900 text-white"
                              : "rounded-bl-sm border border-slate-200 bg-white text-slate-800",
                        )}
                      >
                        {msg.content || "[非文本消息]"}
                      </div>
                      <div className="mt-1 flex items-center gap-1.5 px-1 text-[11px] text-slate-400">
                        <span>{formatTime(msg.createdAt)}</span>
                        {isAgentSide && msg.deliveryStatus === "sent" && (
                          <Check className="h-3 w-3 text-emerald-500" />
                        )}
                        {isAgentSide && msg.deliveryStatus === "failed" && (
                          <span className="inline-flex items-center gap-1 text-rose-500">
                            <AlertCircle className="h-3 w-3" />
                            {msg.failureReason || "发送失败"}
                          </span>
                        )}
                      </div>
                    </div>
                  );
                })
              )}
              <div ref={bottomRef} />
            </div>

            {/* 底部消息输入区 */}
            <div className="border-t border-slate-200 bg-white p-4">
              {sendError && (
                <div className="mb-2 flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-1.5 text-xs text-rose-700">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" />
                  <span>{sendError}</span>
                </div>
              )}
              <div className="flex items-end gap-2">
                <textarea
                  rows={2}
                  value={draft}
                  disabled={isClosed || !currentAgentId}
                  onChange={(e) => setDraft(e.target.value)}
                  onKeyDown={handleKeyDown}
                  placeholder={
                    isClosed
                      ? "该会话已解决关闭，无法继续回复"
                      : !currentAgentId
                        ? "请先在右上角选择当前坐席账号"
                        : "输入回复内容，按 Enter 发送，Shift + Enter 换行..."
                  }
                  className="flex-1 resize-none rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-slate-400 disabled:bg-slate-50 disabled:text-slate-400"
                />
                <button
                  type="button"
                  disabled={isClosed || !currentAgentId || !draft.trim() || sendMutation.isPending}
                  onClick={handleSend}
                  className="inline-flex h-10 items-center gap-1.5 rounded-xl bg-slate-900 px-4 text-sm font-medium text-white hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  <Send className="h-4 w-4" />
                  发送
                </button>
              </div>
            </div>
          </>
        )}
      </section>

      {/* 右栏：访客档案与插件插槽 */}
      <aside className="hidden flex-col gap-4 overflow-y-auto border-l border-slate-200 bg-white p-4 lg:col-span-3 lg:flex">
        <div className="rounded-xl border border-slate-200 p-4">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
            访客与会话信息
          </h3>
          {activeConversation ? (
            <dl className="mt-3 space-y-2.5 text-xs">
              <div className="flex justify-between gap-2">
                <dt className="text-slate-400">访客昵称</dt>
                <dd className="font-medium text-slate-800">
                  {activeConversation.visitorName ?? "-"}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-slate-400">来源渠道</dt>
                <dd className="font-medium text-slate-800">
                  {activeConversation.channelName ??
                    CHANNEL_LABELS[activeConversation.channelType ?? ""] ??
                    "-"}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-slate-400">协同模式</dt>
                <dd className="font-medium text-slate-800">{activeConversation.handlingMode}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-slate-400">当前消息数</dt>
                <dd className="font-medium text-slate-800">{activeConversation.lastSeq}</dd>
              </div>
            </dl>
          ) : (
            <p className="mt-2 text-xs text-slate-400">选中会话后展示访客详情</p>
          )}
        </div>

        <AiCopilotPanel
          conversationId={activeConversationId}
          isClosed={isClosed}
          onAdoptToDraft={(text, interactionId) => {
            setDraft(text);
            adoptedRef.current = { interactionId, originalText: text };
          }}
        />

        {registry.agentSidebarPanels.length > 0 && (
          <div className="rounded-xl border border-slate-200 p-4">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              扩展插件面板
            </h3>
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
          </div>
        )}
      </aside>
    </div>
  );
}
