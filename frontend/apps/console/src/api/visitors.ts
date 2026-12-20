import { apiRequest } from "./client";

export interface VisitorIdentityView {
  channelId: string;
  channelType: string | null;
  channelName: string | null;
  externalUid: string;
}

export interface VisitorConversationHistoryItem {
  id: string;
  channelId: string;
  channelType: string | null;
  channelName: string | null;
  status: string;
  lastSeq: number;
  lastMessagePreview: string | null;
  lastMessageAt: string | null;
  createdAt: string;
}

export interface VisitorProfileView {
  id: string;
  displayName: string | null;
  phone: string | null;
  email: string | null;
  avatarUrl: string | null;
  attributes: Record<string, unknown>;
  lastSeenAt: string | null;
  createdAt: string;
  identities: VisitorIdentityView[];
  conversations: VisitorConversationHistoryItem[];
}

export interface UpdateVisitorPayload {
  displayName?: string;
  phone?: string;
  email?: string;
  attributes?: Record<string, string>;
}

export function getVisitorProfile(visitorId: string, historyLimit = 20): Promise<VisitorProfileView> {
  return apiRequest<VisitorProfileView>(
    `/api/v1/visitors/${visitorId}?historyLimit=${historyLimit}`,
  );
}

export function updateVisitorProfile(
  visitorId: string,
  payload: UpdateVisitorPayload,
): Promise<VisitorProfileView> {
  return apiRequest<VisitorProfileView>(`/api/v1/visitors/${visitorId}`, {
    method: "PATCH",
    body: JSON.stringify(payload),
  });
}
