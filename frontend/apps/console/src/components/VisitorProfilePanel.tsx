import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { History, Pencil, Plus, Save, Trash2, X } from "lucide-react";
import { ApiRequestError } from "../api/client";
import { getVisitorProfile, updateVisitorProfile } from "../api/visitors";
import { cn } from "../lib/utils";

interface CustomAttrRow {
  key: string;
  value: string;
}

const STATUS_LABELS: Record<string, string> = {
  open: "接待中",
  queued: "排队中",
  bot: "AI 接待",
  resolved: "已解决",
  closed: "已关闭",
};

function formatShortTime(value: string | null): string {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleString("zh-CN", {
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
}

/**
 * 坐席工作台右栏：访客档案详情编辑、自定义属性维护与历史会话回溯面板。
 */
export function VisitorProfilePanel({
  visitorId,
  activeConversationId,
  onSelectConversation,
}: {
  visitorId: string;
  activeConversationId: string;
  onSelectConversation: (conversationId: string) => void;
}) {
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  const [displayName, setDisplayName] = useState("");
  const [phone, setPhone] = useState("");
  const [email, setEmail] = useState("");
  const [note, setNote] = useState("");
  const [customAttrs, setCustomAttrs] = useState<CustomAttrRow[]>([]);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const { data: profile, isLoading } = useQuery({
    queryKey: ["visitor", visitorId],
    queryFn: () => getVisitorProfile(visitorId, 20),
    enabled: Boolean(visitorId),
  });

  useEffect(() => {
    setEditing(false);
    setErrorMsg(null);
  }, [visitorId]);

  const startEdit = () => {
    if (!profile) return;
    setDisplayName(profile.displayName ?? "");
    setPhone(profile.phone ?? "");
    setEmail(profile.email ?? "");
    const rawAttrs = profile.attributes ?? {};
    setNote(typeof rawAttrs.note === "string" ? rawAttrs.note : "");
    const extra: CustomAttrRow[] = Object.entries(rawAttrs)
      .filter(([k]) => k !== "note")
      .map(([k, v]) => ({ key: k, value: String(v ?? "") }));
    setCustomAttrs(extra);
    setErrorMsg(null);
    setEditing(true);
  };

  const saveMutation = useMutation({
    mutationFn: () => {
      const attributes: Record<string, string> = {};
      if (note.trim()) {
        attributes.note = note.trim();
      }
      for (const row of customAttrs) {
        if (row.key.trim() && row.value.trim()) {
          attributes[row.key.trim()] = row.value.trim();
        }
      }
      return updateVisitorProfile(visitorId, {
        displayName: displayName.trim() || undefined,
        phone: phone.trim(),
        email: email.trim(),
        attributes,
      });
    },
    onSuccess: () => {
      setEditing(false);
      setErrorMsg(null);
      void queryClient.invalidateQueries({ queryKey: ["visitor", visitorId] });
      void queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "保存访客档案失败");
    },
  });

  if (isLoading || !profile) {
    return (
      <div className="rounded-xl border border-slate-200 p-4 text-xs text-slate-400">
        正在加载访客档案...
      </div>
    );
  }

  const rawAttrs = profile.attributes ?? {};
  const displayNote = typeof rawAttrs.note === "string" ? rawAttrs.note : "";
  const displayCustomEntries = Object.entries(rawAttrs).filter(([k]) => k !== "note");

  return (
    <div className="space-y-3">
      {/* 客户档案卡片 */}
      <div className="rounded-xl border border-slate-200 p-4">
        <div className="flex items-center justify-between">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
            客户档案
          </h3>
          {!editing ? (
            <button
              type="button"
              onClick={startEdit}
              className="inline-flex items-center gap-1 rounded-md px-2 py-0.5 text-[11px] font-medium text-slate-600 hover:bg-slate-100"
            >
              <Pencil className="h-3 w-3" />
              编辑
            </button>
          ) : (
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => setEditing(false)}
                className="inline-flex items-center gap-0.5 rounded-md px-2 py-0.5 text-[11px] text-slate-500 hover:bg-slate-100"
              >
                <X className="h-3 w-3" />
                取消
              </button>
              <button
                type="button"
                disabled={saveMutation.isPending}
                onClick={() => saveMutation.mutate()}
                className="inline-flex items-center gap-0.5 rounded-md bg-slate-900 px-2 py-0.5 text-[11px] font-medium text-white hover:bg-slate-800 disabled:opacity-40"
              >
                <Save className="h-3 w-3" />
                保存
              </button>
            </div>
          )}
        </div>

        {errorMsg && (
          <div className="mt-2 rounded-lg bg-rose-50 px-2.5 py-1.5 text-[11px] text-rose-700">
            {errorMsg}
          </div>
        )}

        {!editing ? (
          <dl className="mt-3 space-y-2 text-xs">
            <div className="flex justify-between gap-2">
              <dt className="text-slate-400">昵称</dt>
              <dd className="font-medium text-slate-800">{profile.displayName || "-"}</dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-slate-400">手机</dt>
              <dd className="font-medium text-slate-800">{profile.phone || "-"}</dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-slate-400">邮箱</dt>
              <dd className="truncate font-medium text-slate-800">{profile.email || "-"}</dd>
            </div>
            {displayNote && (
              <div className="rounded-lg bg-slate-50 p-2 text-[11px] text-slate-600">
                <span className="font-medium text-slate-400">备注：</span>
                {displayNote}
              </div>
            )}
            {displayCustomEntries.length > 0 && (
              <div className="space-y-1.5 border-t border-slate-100 pt-2">
                {displayCustomEntries.map(([k, v]) => (
                  <div key={k} className="flex justify-between gap-2">
                    <dt className="truncate text-slate-400">{k}</dt>
                    <dd className="truncate font-medium text-slate-700">{String(v)}</dd>
                  </div>
                ))}
              </div>
            )}
          </dl>
        ) : (
          <div className="mt-3 space-y-2 text-xs">
            <label className="block">
              <span className="text-[11px] text-slate-400">昵称</span>
              <input
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                className="mt-0.5 w-full rounded-lg border border-slate-200 px-2.5 py-1 text-xs outline-none focus:border-slate-400"
              />
            </label>
            <label className="block">
              <span className="text-[11px] text-slate-400">手机号</span>
              <input
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="选填"
                className="mt-0.5 w-full rounded-lg border border-slate-200 px-2.5 py-1 text-xs outline-none focus:border-slate-400"
              />
            </label>
            <label className="block">
              <span className="text-[11px] text-slate-400">邮箱</span>
              <input
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="选填"
                className="mt-0.5 w-full rounded-lg border border-slate-200 px-2.5 py-1 text-xs outline-none focus:border-slate-400"
              />
            </label>
            <label className="block">
              <span className="text-[11px] text-slate-400">客户备注</span>
              <textarea
                rows={2}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="记录客户背景、偏好等..."
                className="mt-0.5 w-full resize-none rounded-lg border border-slate-200 px-2.5 py-1 text-xs outline-none focus:border-slate-400"
              />
            </label>

            <div className="border-t border-slate-100 pt-2">
              <div className="mb-1.5 flex items-center justify-between">
                <span className="text-[11px] text-slate-400">自定义属性</span>
                <button
                  type="button"
                  onClick={() => setCustomAttrs((prev) => [...prev, { key: "", value: "" }])}
                  className="inline-flex items-center gap-0.5 text-[11px] font-medium text-indigo-600 hover:text-indigo-700"
                >
                  <Plus className="h-3 w-3" />
                  新增字段
                </button>
              </div>
              <div className="space-y-1.5">
                {customAttrs.map((row, idx) => (
                  <div key={idx} className="flex items-center gap-1">
                    <input
                      value={row.key}
                      onChange={(e) =>
                        setCustomAttrs((prev) =>
                          prev.map((item, i) => (i === idx ? { ...item, key: e.target.value } : item)),
                        )
                      }
                      placeholder="字段名"
                      className="w-20 rounded border border-slate-200 px-1.5 py-1 text-[11px] outline-none focus:border-slate-400"
                    />
                    <input
                      value={row.value}
                      onChange={(e) =>
                        setCustomAttrs((prev) =>
                          prev.map((item, i) => (i === idx ? { ...item, value: e.target.value } : item)),
                        )
                      }
                      placeholder="字段值"
                      className="min-w-0 flex-1 rounded border border-slate-200 px-1.5 py-1 text-[11px] outline-none focus:border-slate-400"
                    />
                    <button
                      type="button"
                      onClick={() => setCustomAttrs((prev) => prev.filter((_, i) => i !== idx))}
                      className="rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-rose-500"
                    >
                      <Trash2 className="h-3 w-3" />
                    </button>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </div>

      {/* 历史会话回溯 */}
      <div className="rounded-xl border border-slate-200 p-4">
        <div className="flex items-center justify-between">
          <h3 className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
            <History className="h-3.5 w-3.5" />
            历史会话（{profile.conversations.length}）
          </h3>
        </div>
        <div className="mt-2.5 max-h-48 space-y-1.5 overflow-y-auto">
          {profile.conversations.map((item) => {
            const isCurrent = item.id === activeConversationId;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectConversation(item.id)}
                className={cn(
                  "w-full rounded-lg border px-2.5 py-2 text-left transition-colors",
                  isCurrent
                    ? "border-slate-900 bg-slate-900/5"
                    : "border-slate-100 hover:border-slate-200 hover:bg-slate-50",
                )}
              >
                <div className="flex items-center justify-between gap-2 text-[11px]">
                  <span className="font-medium text-slate-700">
                    {STATUS_LABELS[item.status] ?? item.status}
                    {isCurrent ? " · 当前" : ""}
                  </span>
                  <span className="text-[10px] text-slate-400">
                    {formatShortTime(item.lastMessageAt ?? item.createdAt)}
                  </span>
                </div>
                <p className="mt-0.5 truncate text-[11px] text-slate-500">
                  {item.lastMessagePreview || "（无消息预览）"}
                </p>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
