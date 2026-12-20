import { apiRequest } from "./client";

export interface QuickReplyView {
  id: string;
  shortcut: string;
  title: string;
  content: string;
  category: string | null;
  createdBy: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateQuickReplyPayload {
  shortcut: string;
  title: string;
  content: string;
  category?: string;
}

export interface UpdateQuickReplyPayload {
  shortcut?: string;
  title?: string;
  content?: string;
  category?: string;
}

export function listQuickReplies(keyword?: string): Promise<QuickReplyView[]> {
  const qs = keyword && keyword.trim() ? `?keyword=${encodeURIComponent(keyword.trim())}` : "";
  return apiRequest<QuickReplyView[]>(`/api/v1/quick-replies${qs}`);
}

export function createQuickReply(payload: CreateQuickReplyPayload): Promise<QuickReplyView> {
  return apiRequest<QuickReplyView>("/api/v1/quick-replies", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export function updateQuickReply(
  id: string,
  payload: UpdateQuickReplyPayload,
): Promise<QuickReplyView> {
  return apiRequest<QuickReplyView>(`/api/v1/quick-replies/${id}`, {
    method: "PATCH",
    body: JSON.stringify(payload),
  });
}

export function deleteQuickReply(id: string): Promise<void> {
  return apiRequest<void>(`/api/v1/quick-replies/${id}`, {
    method: "DELETE",
  });
}
