import { apiRequest } from "./client";

export interface ConversationItemView {
  id: string;
  channelId: string;
  channelType: string | null;
  channelName: string | null;
  visitorId: string;
  visitorName: string | null;
  visitorAvatarUrl: string | null;
  assigneeAgentId: string | null;
  status: string;
  handlingMode: string;
  tags: string[];
  lastSeq: number;
  lastMessagePreview: string | null;
  lastMessageAt: string | null;
  unreadAgentCount: number;
  unreadVisitorCount: number;
  replyDeadlineAt: string | null;
  replyQuotaRemaining: number | null;
  createdAt: string;
}

export interface MessageView {
  id: string;
  conversationId: string;
  seq: number;
  clientMsgId: string | null;
  externalMsgId: string | null;
  senderType: "visitor" | "agent" | "ai" | "system";
  senderId: string | null;
  visibility: "public" | "internal";
  msgType: string;
  content: string | null;
  payload: Record<string, unknown> | null;
  deliveryStatus: "pending" | "sent" | "failed";
  failureReason: string | null;
  createdAt: string;
}

export function listConversations(params?: {
  status?: string;
  assigneeAgentId?: string;
  limit?: number;
}): Promise<ConversationItemView[]> {
  const query = new URLSearchParams();
  if (params?.status) query.set("status", params.status);
  if (params?.assigneeAgentId) query.set("assigneeAgentId", params.assigneeAgentId);
  if (params?.limit) query.set("limit", String(params.limit));
  const qs = query.toString();
  return apiRequest<ConversationItemView[]>(`/api/v1/conversations${qs ? `?${qs}` : ""}`);
}

export function listConversationMessages(
  conversationId: string,
  afterSeq?: number,
  limit = 100,
): Promise<MessageView[]> {
  const query = new URLSearchParams({ limit: String(limit) });
  if (afterSeq && afterSeq > 0) {
    query.set("afterSeq", String(afterSeq));
  }
  return apiRequest<MessageView[]>(`/api/v1/conversations/${conversationId}/messages?${query.toString()}`);
}

export interface SendAgentMessagePayload {
  clientMsgId?: string;
  msgType?: "text" | "image" | "file";
  content?: string;
  mediaUrl?: string;
  fileName?: string;
  sizeBytes?: number;
  mimeType?: string;
}

export function sendAgentMessage(
  conversationId: string,
  payload: SendAgentMessagePayload,
): Promise<MessageView> {
  return apiRequest<MessageView>(`/api/v1/conversations/${conversationId}/messages`, {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export function retryAgentMessage(
  conversationId: string,
  messageId: string,
): Promise<MessageView> {
  return apiRequest<MessageView>(
    `/api/v1/conversations/${conversationId}/messages/${messageId}/retry`,
    {
      method: "POST",
    },
  );
}

export function assignConversation(conversationId: string, agentId?: string): Promise<unknown> {
  return apiRequest(`/api/v1/conversations/${conversationId}/assign`, {
    method: "POST",
    body: JSON.stringify(agentId ? { agentId } : {}),
  });
}

export function markConversationRead(conversationId: string): Promise<unknown> {
  return apiRequest(`/api/v1/conversations/${conversationId}/read`, {
    method: "POST",
  });
}

export function resolveConversation(conversationId: string): Promise<unknown> {
  return apiRequest(`/api/v1/conversations/${conversationId}/resolve`, {
    method: "POST",
  });
}

export function updateConversationTags(
  conversationId: string,
  tags: string[],
): Promise<{ conversationId: string; tags: string[] }> {
  return apiRequest<{ conversationId: string; tags: string[] }>(
    `/api/v1/conversations/${conversationId}/tags`,
    {
      method: "PUT",
      body: JSON.stringify({ tags }),
    },
  );
}
