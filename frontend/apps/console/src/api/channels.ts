import { apiRequest } from "./client";

export interface ChannelView {
  id: string;
  channelType: string;
  channelKey: string;
  name: string;
  aiMode: string;
  config: Record<string, unknown>;
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateChannelPayload {
  channelType: string;
  channelKey: string;
  name: string;
  aiMode?: string;
  config?: Record<string, unknown>;
  enabled?: boolean;
}

export interface UpdateChannelPayload {
  name?: string;
  aiMode?: string;
  config?: Record<string, unknown>;
  enabled?: boolean;
}

export function listChannels(): Promise<ChannelView[]> {
  return apiRequest<ChannelView[]>("/api/v1/channels");
}

export function createChannel(payload: CreateChannelPayload): Promise<ChannelView> {
  return apiRequest<ChannelView>("/api/v1/channels", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export function updateChannel(id: string, payload: UpdateChannelPayload): Promise<ChannelView> {
  return apiRequest<ChannelView>(`/api/v1/channels/${id}`, {
    method: "PATCH",
    body: JSON.stringify(payload),
  });
}
