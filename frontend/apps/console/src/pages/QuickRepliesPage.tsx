import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, Pencil, Plus, Search, Trash2, Zap } from "lucide-react";
import { ApiRequestError } from "../api/client";
import {
  createQuickReply,
  deleteQuickReply,
  listQuickReplies,
  updateQuickReply,
  type QuickReplyView,
} from "../api/quickReplies";
import { cn } from "../lib/utils";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

/**
 * 坐席快捷回复话术库管理页（所有坐席可浏览检索，管理员可增删改）。
 */
export function QuickRepliesPage() {
  const queryClient = useQueryClient();
  const currentAgent = useWorkspaceStore((state) => state.currentAgent);
  const isAdmin = currentAgent?.role === "admin";

  const [keyword, setKeyword] = useState("");
  const [shortcut, setShortcut] = useState("");
  const [title, setTitle] = useState("");
  const [category, setCategory] = useState("");
  const [content, setContent] = useState("");
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [editShortcut, setEditShortcut] = useState("");
  const [editTitle, setEditTitle] = useState("");
  const [editCategory, setEditCategory] = useState("");
  const [editContent, setEditContent] = useState("");

  const { data: items = [], isLoading } = useQuery({
    queryKey: ["quick-replies", keyword],
    queryFn: () => listQuickReplies(keyword),
  });

  const createMutation = useMutation({
    mutationFn: () =>
      createQuickReply({
        shortcut: shortcut.trim(),
        title: title.trim(),
        category: category.trim() || undefined,
        content: content.trim(),
      }),
    onSuccess: () => {
      setErrorMsg(null);
      setShortcut("");
      setTitle("");
      setCategory("");
      setContent("");
      void queryClient.invalidateQueries({ queryKey: ["quick-replies"] });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "创建快捷回复失败");
    },
  });

  const updateMutation = useMutation({
    mutationFn: (id: string) =>
      updateQuickReply(id, {
        shortcut: editShortcut.trim(),
        title: editTitle.trim(),
        category: editCategory.trim(),
        content: editContent.trim(),
      }),
    onSuccess: () => {
      setErrorMsg(null);
      setEditingId(null);
      void queryClient.invalidateQueries({ queryKey: ["quick-replies"] });
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiRequestError ? err.message : "更新快捷回复失败");
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => deleteQuickReply(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["quick-replies"] });
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!shortcut.trim() || !title.trim() || !content.trim()) {
      setErrorMsg("请填写快捷码、标题与回复正文");
      return;
    }
    createMutation.mutate();
  };

  const startEdit = (item: QuickReplyView) => {
    if (editingId === item.id) {
      setEditingId(null);
      return;
    }
    setEditingId(item.id);
    setEditShortcut(item.shortcut);
    setEditTitle(item.title);
    setEditCategory(item.category ?? "");
    setEditContent(item.content);
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-6">
      <div className={cn("grid grid-cols-1 gap-6", isAdmin && "lg:grid-cols-3")}>
        {isAdmin && (
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">新建快捷回复</h2>
            <p className="mt-1 text-xs text-slate-500">
              在会话输入框输入 <code className="rounded bg-slate-100 px-1">/快捷码</code> 即可快速匹配填入。
            </p>

            <form onSubmit={handleSubmit} className="mt-4 space-y-3.5">
              <div>
                <label className="block text-xs font-medium text-slate-700">快捷码</label>
                <input
                  value={shortcut}
                  onChange={(e) => setShortcut(e.target.value)}
                  placeholder="例如：hello / refund"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">话术标题</label>
                <input
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="例如：退换货政策说明"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">分类（可选）</label>
                <input
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  placeholder="例如：售前 / 售后 / 物流"
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">回复正文</label>
                <textarea
                  rows={4}
                  value={content}
                  onChange={(e) => setContent(e.target.value)}
                  placeholder="输入常用回复内容..."
                  className="mt-1 w-full resize-none rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-slate-400"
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
                disabled={createMutation.isPending}
                className="inline-flex w-full items-center justify-center gap-1.5 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
              >
                <Plus className="h-4 w-4" />
                保存快捷回复
              </button>
            </form>
          </section>
        )}

        <section className={cn("rounded-xl border border-slate-200 bg-white p-5", isAdmin && "lg:col-span-2")}>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
                <Zap className="h-4 w-4 text-amber-500" />
                团队快捷回复库
              </h2>
              {!isAdmin && (
                <p className="mt-0.5 text-xs text-slate-400">在收件箱输入框键入 / 可即时调出，增删改需管理员操作。</p>
              )}
            </div>

            <div className="relative w-56">
              <Search className="pointer-events-none absolute left-2.5 top-2 h-3.5 w-3.5 text-slate-400" />
              <input
                value={keyword}
                onChange={(e) => setKeyword(e.target.value)}
                placeholder="搜索快捷码或内容..."
                className="w-full rounded-lg border border-slate-200 py-1.5 pl-8 pr-3 text-xs outline-none focus:border-slate-400"
              />
            </div>
          </div>

          {isLoading ? (
            <p className="mt-6 text-xs text-slate-400">正在加载快捷回复...</p>
          ) : items.length === 0 ? (
            <p className="mt-6 text-sm text-slate-500">暂无快捷回复话术。</p>
          ) : (
            <div className="mt-4 space-y-3">
              {items.map((item) => (
                <div key={item.id} className="rounded-xl border border-slate-200 p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <code className="rounded bg-slate-900 px-2 py-0.5 text-xs font-medium text-white">
                        /{item.shortcut}
                      </code>
                      <span className="text-sm font-semibold text-slate-900">{item.title}</span>
                      {item.category && (
                        <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-500">
                          {item.category}
                        </span>
                      )}
                    </div>

                    {isAdmin && (
                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => startEdit(item)}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2 py-1 text-xs text-slate-600 hover:bg-slate-50"
                        >
                          <Pencil className="h-3 w-3" />
                          编辑
                        </button>
                        <button
                          type="button"
                          disabled={deleteMutation.isPending}
                          onClick={() => deleteMutation.mutate(item.id)}
                          className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-2 py-1 text-xs text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                        >
                          <Trash2 className="h-3 w-3" />
                          删除
                        </button>
                      </div>
                    )}
                  </div>

                  <p className="mt-2 whitespace-pre-wrap text-xs leading-relaxed text-slate-600">
                    {item.content}
                  </p>

                  {isAdmin && editingId === item.id && (
                    <div className="mt-3 space-y-2.5 rounded-lg border border-slate-100 bg-slate-50/70 p-3">
                      <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                        <input
                          value={editShortcut}
                          onChange={(e) => setEditShortcut(e.target.value)}
                          placeholder="快捷码"
                          className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                        />
                        <input
                          value={editTitle}
                          onChange={(e) => setEditTitle(e.target.value)}
                          placeholder="标题"
                          className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                        />
                        <input
                          value={editCategory}
                          onChange={(e) => setEditCategory(e.target.value)}
                          placeholder="分类"
                          className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                        />
                      </div>
                      <textarea
                        rows={3}
                        value={editContent}
                        onChange={(e) => setEditContent(e.target.value)}
                        className="w-full resize-none rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs outline-none focus:border-slate-400"
                      />
                      <div className="flex justify-end gap-2">
                        <button
                          type="button"
                          onClick={() => setEditingId(null)}
                          className="rounded-lg border border-slate-200 bg-white px-3 py-1 text-xs text-slate-600 hover:bg-slate-50"
                        >
                          取消
                        </button>
                        <button
                          type="button"
                          disabled={updateMutation.isPending}
                          onClick={() => updateMutation.mutate(item.id)}
                          className="rounded-lg bg-slate-900 px-3 py-1 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-40"
                        >
                          保存修改
                        </button>
                      </div>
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
