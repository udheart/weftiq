import { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, Check, Sparkles, Square, X } from "lucide-react";
import {
  fetchAiStatus,
  listAiInteractions,
  streamCopilotSuggest,
  updateAiAdoption,
  type AiInteractionView,
} from "../api/ai";
import { cn } from "../lib/utils";

interface AiCopilotPanelProps {
  conversationId: string | null;
  isClosed: boolean;
  onAdoptToDraft: (text: string, interactionId: string) => void;
}

const ADOPTION_LABELS: Record<string, { label: string; cls: string }> = {
  pending: { label: "待处理", cls: "bg-slate-100 text-slate-600" },
  adopted: { label: "已采纳", cls: "bg-emerald-50 text-emerald-700" },
  edited: { label: "编辑采纳", cls: "bg-sky-50 text-sky-700" },
  rejected: { label: "已忽略", cls: "bg-slate-100 text-slate-400" },
  sent_auto: { label: "自动回复", cls: "bg-indigo-50 text-indigo-700" },
};

/**
 * 坐席工作台右侧栏 AI 副驾驶面板：支持 SSE 逐字流式推荐回复、采纳回填与历史协同记录展示。
 */
export function AiCopilotPanel({ conversationId, isClosed, onAdoptToDraft }: AiCopilotPanelProps) {
  const queryClient = useQueryClient();
  const [streaming, setStreaming] = useState(false);
  const [streamText, setStreamText] = useState("");
  const [latestDone, setLatestDone] = useState<AiInteractionView | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const { data: aiStatus } = useQuery({
    queryKey: ["ai-status"],
    queryFn: fetchAiStatus,
    staleTime: 60_000,
    retry: false,
  });

  const { data: interactions = [] } = useQuery({
    queryKey: ["ai-interactions", conversationId],
    queryFn: () => listAiInteractions(conversationId!, 6),
    enabled: Boolean(conversationId),
  });

  // 切换会话或卸载时中断未完成的流式生成并重置状态
  useEffect(() => {
    abortRef.current?.abort();
    abortRef.current = null;
    setStreaming(false);
    setStreamText("");
    setLatestDone(null);
    setErrorMsg(null);
  }, [conversationId]);

  const rejectMutation = useMutation({
    mutationFn: (interactionId: string) =>
      updateAiAdoption(interactionId, { adoptionStatus: "rejected" }),
    onSuccess: (updated) => {
      if (latestDone?.id === updated.id) {
        setLatestDone(null);
        setStreamText("");
      }
      void queryClient.invalidateQueries({ queryKey: ["ai-interactions", conversationId] });
    },
  });

  const handleGenerate = async () => {
    if (!conversationId || streaming) return;
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;

    setStreaming(true);
    setStreamText("");
    setLatestDone(null);
    setErrorMsg(null);

    try {
      await streamCopilotSuggest(
        conversationId,
        {
          onDelta: (delta) => {
            setStreamText((prev) => prev + delta);
          },
          onDone: (interaction) => {
            setLatestDone(interaction);
            if (interaction.outputText) {
              setStreamText(interaction.outputText);
            }
            void queryClient.invalidateQueries({ queryKey: ["ai-interactions", conversationId] });
          },
          onError: (msg) => {
            setErrorMsg(msg);
          },
        },
        controller.signal,
      );
    } catch (err) {
      if (!(err instanceof DOMException && err.name === "AbortError")) {
        setErrorMsg("流式连接中断，请稍后重试");
      }
    } finally {
      if (abortRef.current === controller) {
        abortRef.current = null;
      }
      setStreaming(false);
    }
  };

  const handleStop = () => {
    abortRef.current?.abort();
    abortRef.current = null;
    setStreaming(false);
  };

  const aiEnabled = aiStatus?.enabled ?? false;

  return (
    <div className="rounded-xl border border-slate-200 p-4">
      <div className="flex items-center justify-between gap-2">
        <h3 className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-700">
          <Sparkles className="h-3.5 w-3.5 text-indigo-600" />
          AI 副驾驶
        </h3>
        <span
          className={cn(
            "rounded-full px-2 py-0.5 text-[10px] font-medium",
            aiEnabled ? "bg-indigo-50 text-indigo-700" : "bg-slate-100 text-slate-500",
          )}
        >
          {aiEnabled ? (aiStatus?.chatModel || "已启用") : "未启用"}
        </span>
      </div>

      {!aiEnabled && (
        <p className="mt-2.5 rounded-lg bg-slate-50 px-2.5 py-2 text-[11px] leading-relaxed text-slate-500">
          暂未启用 AI 模型。请在后端配置文件开启{" "}
          <code className="rounded bg-white px-1 py-0.5 text-slate-700">weftiq.ai.enabled</code>{" "}
          并填写模型地址、密钥与模型名称。
        </p>
      )}

      <div className="mt-3 flex gap-2">
        {streaming ? (
          <button
            type="button"
            onClick={handleStop}
            className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-700 hover:bg-rose-100"
          >
            <Square className="h-3 w-3 fill-current" />
            停止生成
          </button>
        ) : (
          <button
            type="button"
            disabled={!conversationId || isClosed || !aiEnabled}
            onClick={() => void handleGenerate()}
            className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-40"
          >
            <Sparkles className="h-3.5 w-3.5" />
            生成推荐回复
          </button>
        )}
      </div>

      {errorMsg && (
        <div className="mt-2.5 flex items-start gap-1.5 rounded-lg bg-rose-50 px-2.5 py-2 text-xs text-rose-700">
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          <span>{errorMsg}</span>
        </div>
      )}

      {(streaming || streamText) && (
        <div className="mt-3 rounded-lg border border-indigo-100 bg-indigo-50/40 p-3">
          <div className="whitespace-pre-wrap break-words text-xs leading-relaxed text-slate-800">
            {streamText || "正在思考回复建议..."}
            {streaming && (
              <span className="ml-0.5 inline-block h-3.5 w-1.5 animate-pulse bg-indigo-600 align-middle" />
            )}
          </div>

          {!streaming && latestDone && (
            <div className="mt-2.5 space-y-2 border-t border-indigo-100 pt-2">
              <div className="flex flex-wrap items-center gap-2 text-[10px] text-slate-400">
                <span>{latestDone.modelName}</span>
                <span>· {latestDone.latencyMs} ms</span>
                {latestDone.promptTokens + latestDone.completionTokens > 0 && (
                  <span>· {latestDone.promptTokens + latestDone.completionTokens} tokens</span>
                )}
              </div>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => onAdoptToDraft(streamText, latestDone.id)}
                  className="inline-flex flex-1 items-center justify-center gap-1 rounded-md bg-slate-900 px-2.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800"
                >
                  <Check className="h-3.5 w-3.5" />
                  一键采纳填入
                </button>
                <button
                  type="button"
                  disabled={rejectMutation.isPending}
                  onClick={() => rejectMutation.mutate(latestDone.id)}
                  className="inline-flex items-center justify-center gap-1 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50"
                >
                  <X className="h-3.5 w-3.5" />
                  忽略
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {conversationId && interactions.length > 0 && (
        <div className="mt-4 border-t border-slate-100 pt-3">
          <div className="mb-2 text-[11px] font-medium text-slate-400">近期 AI 协同记录</div>
          <div className="space-y-2">
            {interactions.slice(0, 4).map((item) => {
              const badge = ADOPTION_LABELS[item.adoptionStatus] ?? {
                label: item.adoptionStatus,
                cls: "bg-slate-100 text-slate-500",
              };
              return (
                <div key={item.id} className="rounded-lg border border-slate-100 bg-slate-50/70 p-2">
                  <div className="flex items-center justify-between gap-1 text-[10px]">
                    <span className="font-medium text-slate-500">
                      {item.mode === "auto_reply" ? "自动接待" : "推荐回复"}
                    </span>
                    <div className="flex items-center gap-1">
                      {item.handoffTriggered && (
                        <span className="rounded bg-amber-50 px-1.5 py-0.5 text-amber-700">已转人工</span>
                      )}
                      <span className={cn("rounded px-1.5 py-0.5", badge.cls)}>{badge.label}</span>
                    </div>
                  </div>
                  {item.outputText && (
                    <p className="mt-1 line-clamp-2 text-[11px] leading-relaxed text-slate-700">
                      {item.outputText}
                    </p>
                  )}
                  {item.status === "failed" && item.errorMessage && (
                    <p className="mt-1 line-clamp-2 text-[11px] text-rose-600">{item.errorMessage}</p>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
